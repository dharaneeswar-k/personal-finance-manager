package app.money.exchange;

import app.money.rules.TxnType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every entry as rows. The same file can be imported again: see SheetRows for the column names. */
@Service
class ExportService {
    private static final List<Object> HEADINGS = List.of("Date", "Time", "Type", "Amount", "Account", "To account", "Category", "Shop", "Note",
            "Reference", "Person", "Status", "Id", "Refund of");
    private final JdbcClient db;

    ExportService(JdbcClient db) {
        this.db = db;
    }

    @Transactional(readOnly = true)
    public List<List<Object>> rows() {
        List<List<Object>> out = new ArrayList<>(List.of(HEADINGS));
        out.addAll(db.sql("""
                select t.id, t.txn_date, to_char(t.txn_at at time zone 'Asia/Kolkata', 'HH24:MI') as clock, t.type, t.amount, a.name as account, o.name as other,
                       coalesce((select string_agg(sc.name || '=' || trim(to_char(s.amount / 100.0, 'FM999999999990.00')), '; ' order by s.id)
                                 from txn_split s join category sc on sc.id = s.category_id where s.txn_id = t.id), c.name) as category,
                       t.merchant, t.note, t.ref_no, p.name as person, t.status, t.refund_of
                from txn t join account a on a.id = t.account_id
                left join txn h on h.transfer_group = t.transfer_group and h.id <> t.id and h.deleted_at is null
                left join account o on o.id = h.account_id
                left join category c on c.id = t.category_id
                left join person p on p.id = t.person_id
                where t.deleted_at is null and t.type <> 'TRANSFER_IN'
                order by t.txn_at, t.id""")
                .query((rs, n) -> {
                    List<Object> row = new ArrayList<>();
                    row.add(rs.getObject("txn_date", LocalDate.class));
                    row.add(rs.getString("clock"));
                    row.add(SheetRows.TYPE_WORDS.get(TxnType.valueOf(rs.getString("type"))));
                    row.add(BigDecimal.valueOf(rs.getLong("amount"), 2));
                    for (String column : List.of("account", "other", "category", "merchant", "note", "ref_no", "person")) row.add(rs.getString(column));
                    row.add(switch (rs.getString("status")) {
                        case "NEEDS_CHECK" -> "To check";
                        case "REVERSED" -> "Reversed";
                        default -> null;
                    });
                    row.add(rs.getString("id"));
                    row.add(rs.getString("refund_of"));
                    return row;
                }).list());
        return out;
    }
}
