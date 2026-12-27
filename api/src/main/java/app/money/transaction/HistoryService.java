package app.money.transaction;

import app.money.rules.TxnStatus;
import app.money.rules.TxnType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The History list. Pages are whole days, so a day's total is always complete. */
@Service
class HistoryService {
    private static final int DAYS = 20;
    private final JdbcClient db;
    private final Txns txns;
    private final TransactionService service;

    HistoryService(JdbcClient db, Txns txns, TransactionService service) {
        this.db = db;
        this.txns = txns;
        this.service = service;
    }

    record Filter(Long accountId, Long categoryId, LocalDate from, LocalDate to, String direction, String q, LocalDate before) {}

    /** totalPaise = money out minus refunds that day, among the entries shown. Transfers are not spending. */
    record DayView(LocalDate date, long spentPaise, List<TxnView> items) {}

    record Page(List<DayView> days, LocalDate next) {}

    @Transactional(readOnly = true)
    public Page page(Filter f) {
        Map<String, Object> params = new HashMap<>();
        List<String> where = new ArrayList<>(List.of("t.deleted_at is null"));
        if (f.accountId() != null) add(where, params, "t.account_id = :account", "account", f.accountId());
        else where.add("t.type <> 'TRANSFER_IN'"); // one line per transfer
        if (f.categoryId() != null) {
            add(where, params, "(t.category_id = :category or exists (select 1 from txn_split s where s.txn_id = t.id and s.category_id = :category))",
                    "category", f.categoryId());
        }
        if (f.from() != null) add(where, params, "t.txn_date >= :from", "from", f.from());
        if (f.to() != null) add(where, params, "t.txn_date <= :to", "to", f.to());
        if (f.before() != null) add(where, params, "t.txn_date < :before", "before", f.before());
        // Without an account chosen, moving his own money is neither in nor out.
        if ("in".equals(f.direction())) where.add("t.type in ('INCOME','REFUND','BORROWED','REPAYMENT_IN'" + (f.accountId() != null ? ",'TRANSFER_IN')" : ")"));
        if ("out".equals(f.direction())) where.add("t.type in ('EXPENSE','LENT','REPAYMENT_OUT'" + (f.accountId() != null ? ",'TRANSFER_OUT')" : ")"));
        if (f.q() != null && !f.q().isBlank()) {
            String q = f.q().strip();
            String text = "(t.merchant ilike :q or t.note ilike :q or exists (select 1 from category c where c.id = t.category_id and c.name ilike :q)";
            params.put("q", "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%");
            Long paise = amount(q);
            if (paise != null) {
                text += " or t.amount = :amount";
                params.put("amount", paise);
            }
            where.add(text + ")");
        }
        String matching = " from txn t where " + String.join(" and ", where);
        List<LocalDate> dates = db.sql("select distinct t.txn_date" + matching + " order by t.txn_date desc limit " + (DAYS + 1))
                .params(params).query(LocalDate.class).list();
        if (dates.isEmpty()) return new Page(List.of(), null);
        boolean more = dates.size() > DAYS;
        List<LocalDate> shown = more ? dates.subList(0, DAYS) : dates;
        params.put("oldest", shown.getLast());
        List<Long> ids = db.sql("select t.id" + matching + " and t.txn_date >= :oldest order by t.txn_at desc, t.id desc")
                .params(params).query(Long.class).list();
        Map<Long, Txn> byId = txns.findAllById(ids).stream().collect(Collectors.toMap(Txn::getId, Function.identity()));
        Map<LocalDate, List<TxnView>> byDay = service.views(ids.stream().map(byId::get).toList()).stream()
                .collect(Collectors.groupingBy(TxnView::date));
        return new Page(shown.stream().map(d -> new DayView(d, spent(byDay.get(d)), byDay.get(d))).toList(), more ? shown.getLast() : null);
    }

    private static long spent(List<TxnView> items) {
        return -items.stream().filter(t -> t.status() != TxnStatus.REVERSED && (t.type() == TxnType.EXPENSE || t.type() == TxnType.REFUND))
                .mapToLong(TxnView::amountPaise).sum();
    }

    private static void add(List<String> where, Map<String, Object> params, String sql, String name, Object value) {
        where.add(sql);
        params.put(name, value);
    }

    private static Long amount(String q) {
        String number = q.replaceAll("[₹,\\s]", "");
        if (!number.matches("\\d{1,9}(\\.\\d{1,2})?")) return null;
        return new BigDecimal(number).movePointRight(2).longValueExact();
    }
}
