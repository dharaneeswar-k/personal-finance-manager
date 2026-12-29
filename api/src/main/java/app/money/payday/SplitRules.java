package app.money.payday;

import app.money.common.ApiException;
import app.money.payday.Line.Kind;
import app.money.rules.SalarySplit;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** How much he wants for each part: rupees, or a percent of the salary. A goal or a cost without a rule gets what it needs each month. */
@Component
class SplitRules {
    private final JdbcClient db;

    SplitRules(JdbcClient db) {
        this.db = db;
    }

    /** ref: the goal or the cost, null for a part of his own. One of amount and percent is null. */
    record Rule(Long id, Kind kind, Long ref, String name, Long amount, Integer percent) {
        long of(long salary) {
            return amount != null ? amount : SalarySplit.percent(salary, percent);
        }
    }

    List<Rule> all() {
        return db.sql("select id, kind, coalesce(goal_id, cost_id), name, amount, percent from split_part order by id").query((rs, n) -> new Rule(rs.getLong(1),
                Kind.valueOf(rs.getString(2)), rs.getObject(3, Long.class), rs.getString(4), rs.getObject(5, Long.class), rs.getObject(6, Integer.class))).list();
    }

    /** These are all the rules now. A part of his own keeps its id, so a running month still knows it. */
    void replace(List<Rule> rules) {
        List<Long> keep = rules.stream().filter(r -> r.ref() == null).map(Rule::id).filter(Objects::nonNull).toList();
        for (Rule old : all()) if (!keep.contains(old.id())) db.sql("delete from split_part where id = ?").param(old.id()).update();
        for (Rule r : rules) {
            if (!r.kind().isHis() || (r.amount() == null) == (r.percent() == null)) throw ApiException.bad("PART", "Type rupees or a percent for each part.");
            if (r.ref() == null && (r.name() == null || r.name().isBlank())) throw ApiException.bad("NAME", "Give each part a name.");
            if (r.id() != null && r.ref() == null) {
                db.sql("update split_part set kind = ?, name = ?, amount = ?, percent = ? where id = ?").params(r.kind().name(), r.name().strip(), r.amount(), r.percent(), r.id()).update();
                continue;
            }
            db.sql("insert into split_part (kind, goal_id, cost_id, name, amount, percent) values (?, ?, ?, ?, ?, ?)")
                    .params(r.kind().name(), r.kind() == Kind.GOAL ? r.ref() : null, r.kind() == Kind.COST ? r.ref() : null, r.ref() == null ? r.name().strip() : null, r.amount(), r.percent()).update();
        }
    }
}
