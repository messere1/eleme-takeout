package cn.edu.tju.takeout.wallet;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.order.Order;
import cn.edu.tju.takeout.points.PointRefundService;
import com.fasterxml.jackson.databind.*;
import java.time.*;
import java.util.Map;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

class WalletIntegrationTest {
    private final ObjectMapper json = new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final UserPrincipal customer = new UserPrincipal(1L,"CUSTOMER");
    private final UserPrincipal merchant = new UserPrincipal(1L,"MERCHANT");
    private WalletStore store;
    private WalletService service;
    private WalletCommands commands;
    private WalletCredit credit;
    private JdbcTemplate db;
    private String buyer;
    private String seller;

    @BeforeEach
    void setup() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:"+WalletData.id()
                +";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1","sa","");
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(source);
        db = new JdbcTemplate(source);
        store = new WalletStore(db, Clock.fixed(Instant.parse("2026-12-19T00:00:00Z"), ZoneOffset.UTC));
        credit = new WalletCredit(store);
        service = new WalletService(store,credit);
        ReflectionTestUtils.setField(service,"channel","SUCCESS");
        ReflectionTestUtils.setField(service,"rechargeChannel","SUCCESS");
        commands = new WalletCommands(store,json,new TransactionTemplate(new DataSourceTransactionManager(source)));
        service.open("CUSTOMER",1);
        service.open("MERCHANT",1);
        buyer = store.owner("CUSTOMER",1);
        seller = store.owner("MERCHANT",1);
        db.execute("SET REFERENTIAL_INTEGRITY FALSE");
        db.update("INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,created_at) VALUES(1,'A',1,1,100,'COMPLETED',CURRENT_TIMESTAMP)");
        db.execute("SET REFERENTIAL_INTEGRITY TRUE");
    }

    @AfterEach
    void cleanup() { db.execute("SHUTDOWN"); }

    private JsonNode amount(String value) {
        return json.createObjectNode().put("amount",value).put("channel","SIMULATED");
    }

    private Object recharge(String key,String value) {
        var body = amount(value);
        return commands.run(customer,"recharge",key,body,()->service.recharge(customer,body));
    }

    @Test
    void replayAndRollback() throws Exception {
        assertEquals(json.readTree(json.writeValueAsString(recharge("a","999.99"))),recharge("a","999.99"));
        assertThrows(BusinessException.class,()->recharge("a","1"));
        assertEquals(0,store.lock(buyer).bonus());
        assertThrows(IllegalStateException.class,()->commands.run(customer,"test","b",amount("1"),()->{
            service.recharge(customer,amount("1000"));
            throw new IllegalStateException();
        }));
        assertEquals(99999,store.lock(buyer).principal());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM wallet_transactions",Integer.class));
        ReflectionTestUtils.setField(service,"rechargeChannel","FAILED");
        assertThrows(BusinessException.class,()->recharge("c","1"));
        assertEquals(99999,store.lock(buyer).principal());
    }

    @Test
    void withdrawalUsesSpentLotAndReversesOnce() {
        recharge("a","1000");
        recharge("b","2000");
        assertEquals(20000,store.lock(buyer).bonus());
        db.update("UPDATE wallet_rules SET fee_bps=100");
        db.update("INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit) VALUES(1,'tx',1,10000,0,10000,0)");
        var w = store.lock(buyer);
        var split = w.purchase(10000);
        store.save(w);
        store.spendBonus(buyer,1,split.reward());
        var result = (Map<?,?>)service.withdraw(customer,amount("1200"));
        assertEquals("1088.00",result.get("netAmount"));
        assertEquals("110.00",result.get("bonusDeducted"));
        assertEquals(9000,store.lock(buyer).bonus());
        assertEquals(120000,store.lock(buyer).frozen());
        service.reconcile((String)result.get("id"),false);
        service.reconcile((String)result.get("id"),false);
        assertEquals(0,store.lock(buyer).frozen());
        assertEquals(300000,store.lock(buyer).principal());
        assertEquals(10000,store.lock(buyer).bonus());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM wallet_transactions WHERE kind='WITHDRAWAL_REVERSAL'",Integer.class));
    }

    @Test
    void dailyInterestAndRepayment() {
        db.update("UPDATE wallets SET vip=true,credit_limit=10000,daily_bps=100 WHERE id=?",buyer);
        var w = store.lock(buyer);
        assertThrows(BusinessException.class,()->w.debit(1,0));
        credit.borrow(w,1,w.purchase(10000).credit());
        store.save(w);
        assertThrows(BusinessException.class,()->w.validateLimit(9999));
        credit.accrue(w);
        assertEquals("0.00",credit.view(w).get("interestDue"));
        db.update("UPDATE wallet_debts SET charged_through=DATE '2026-12-17',due_at=TIMESTAMP '2026-12-17 12:00:00'");
        credit.accrue(w);
        credit.accrue(w);
        assertEquals("2.00",credit.view(w).get("interestDue"));
        recharge("cash","102");
        var result = (Map<?,?>)service.repay(customer,amount("3"));
        assertEquals("2.00",result.get("interestPaid"));
        assertEquals(9900,store.lock(buyer).used());
        service.repay(customer,amount("99"));
        assertNull(credit.view(store.lock(buyer)).get("nextDueAt"));
    }

    private void transfer(UserPrincipal actor,String target) {
        var body = json.createObjectNode().put("recipientWalletId",target).put("amount","1.00");
        commands.run(actor,"transfer",WalletData.id(),body,()->service.transfer(actor,body));
    }

    @Test
    void simultaneousTransfersConserveMoney() throws Exception {
        recharge("cash","10");
        service.recharge(merchant,amount("10"));
        var pool = Executors.newFixedThreadPool(2);
        try {
            var start = new CyclicBarrier(2);
            var a = pool.submit(()->{ start.await(); transfer(customer,seller); return true; });
            var b = pool.submit(()->{ start.await(); transfer(merchant,buyer); return true; });
            assertTrue(a.get(5,TimeUnit.SECONDS));
            assertTrue(b.get(5,TimeUnit.SECONDS));
            assertEquals(1000,store.lock(buyer).principal());
            assertEquals(1000,store.lock(seller).principal());
        } finally { pool.shutdownNow(); }
    }

    @Test
    void merchantShortfallLeavesPendingAndRetryReturnsBonus() {
        recharge("bonus","1000");
        var w = store.lock(buyer);
        w.purchase(10000);
        store.save(w);
        db.update("INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit) VALUES(1,'tx',1,10000,0,10000,0)");
        store.spendBonus(buyer,1,10000);
        var checkout = mock(CheckoutService.class);
        var order = mock(Order.class);
        when(order.getStatus()).thenReturn("COMPLETED");
        when(order.getPaymentStatus()).thenReturn("PAID");
        when(checkout.order(1,1)).thenReturn(order);
        when(checkout.payment(1)).thenReturn(store.one("SELECT * FROM wallet_payments"));
        var points = mock(PointRefundService.class);
        var refunds = new WalletRefundService(store,checkout,points,credit,json);
        var row = (Map<?,?>)refunds.apply(1,1,json.createObjectNode().put("reason","test").put("amount","100"));
        var id = (String)row.get("refundId");
        var body = json.createObjectNode().put("status","APPROVED");
        assertThrows(BusinessException.class,()->refunds.approve(commands,merchant,id,"retry",body));
        assertEquals("PENDING",store.one("SELECT * FROM wallet_refunds").get("status"));
        assertNotNull(store.one("SELECT * FROM wallet_refunds").get("failure_reason"));
        verifyNoInteractions(points);
        service.recharge(merchant,amount("100"));
        when(points.adjustForRefund(any())).thenReturn(new PointRefundService.Adjustment(0,0,
                WalletData.yuan(0),WalletData.yuan(0),WalletData.yuan(10000)));
        refunds.approve(commands,merchant,id,"retry",body);
        assertEquals(10000,store.lock(buyer).bonus());
        assertEquals(10000,db.queryForObject("SELECT reward_left FROM wallet_lots WHERE wallet_id=?",Long.class,buyer));
        assertEquals(0,store.lock(seller).principal());
    }
}
