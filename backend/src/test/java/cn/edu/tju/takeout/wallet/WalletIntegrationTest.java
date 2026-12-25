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
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
    @Test
    void merchantLimitUsesLastCompletedCycleAndBreachDoesNotRestart() {
        var start=store.clock.instant().minus(Duration.ofDays(31));
        db.update("""
                INSERT INTO merchants(id,merchant_name,phone,password_hash,business_scope,created_at)
                VALUES(1,'m','123','test','food',?)
                """,LocalDateTime.ofInstant(start,ZoneOffset.UTC));
        db.update("INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit) VALUES(1,'tx',1,10000,10000,0,0)");
        String tx=store.record("SETTLEMENT_RELEASE",10000,seller,seller,"1","tx");
        db.update("UPDATE wallet_transactions SET created_at=? WHERE id=?",java.sql.Timestamp.from(start.plus(Duration.ofDays(5))),tx);
        var w=store.lock(seller);
        w.refundSettledOrder(8000);
        var result=store.risk.refresh(w);
        assertEquals("80.00",result.get("debtLimit"));
        assertNull(result.get("deadline"));
        w.refundSettledOrder(1);
        store.save(w);
        var later=new WalletStore(db,Clock.offset(store.clock,Duration.ofDays(15)));
        var warning=later.risk.refresh(store.lock(seller));
        assertEquals(true,warning.get("suspended"));
        assertEquals("0.01",warning.get("excess"));
        var restored=store.lock(seller);
        restored.credit(1,0);
        assertEquals(false,later.risk.refresh(restored).get("suspended"));
    }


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
        for (int i=2; i<=5; i++) {
            db.update("""
                    INSERT INTO orders(id,order_no,user_id,shop_id,total_amount,status,created_at)
                    SELECT ?,?,user_id,shop_id,total_amount,status,created_at FROM orders WHERE id=1
                    """,i,"repeat"+i);
        }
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
    void pendingWithdrawalBlocksAnotherReservationButAllowsReplayAndRetryAfterFailure() {
        recharge("fund","1000");
        var body = amount("150");
        java.util.function.Supplier<Object> withdraw = () -> service.withdraw(customer,body);
        var first = (Map<?,?>)commands.run(customer,"withdraw","first",body,withdraw);
        assertEquals("100.00",first.get("bonusDeducted"));
        var replay = (JsonNode)commands.run(customer,"withdraw","first",body,withdraw);
        assertEquals(first.get("id"),replay.path("id").asText());
        var error = assertThrows(BusinessException.class,
                () -> commands.run(customer,"withdraw","second",body,withdraw));
        assertEquals("BUSINESS_CONFLICT",error.code());
        assertEquals(1,db.queryForObject("SELECT COUNT(*) FROM wallet_reservations",Integer.class));
        assertEquals(15000,store.lock(buyer).frozen());
        assertEquals(0,store.lock(buyer).bonus());
        service.reconcile((String)first.get("id"),false);
        var second = (Map<?,?>)commands.run(customer,"withdraw","second",body,withdraw);
        assertEquals("100.00",second.get("bonusDeducted"));
        service.reconcile((String)second.get("id"),true);
        assertEquals(85000,store.lock(buyer).principal());
        assertEquals(0,store.lock(buyer).bonus());
        assertEquals(0,store.lock(buyer).frozen());
    }

    @Test
    void earlierPrincipalOnlySpendingAndWithdrawalsCannotExemptANewGift() {
        recharge("first","500");
        var w=store.lock(buyer);
        w.purchase(50000);
        store.save(w);
        db.update("INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit) VALUES(1,'old',1,50000,50000,0,0)");
        recharge("second","1000");
        var withdrawal=(Map<?,?>)service.withdraw(customer,amount("150"));
        assertEquals("100.00",withdrawal.get("bonusDeducted"));
        service.reconcile((String)withdrawal.get("id"),true);
        recharge("third","1000");
        var next=(Map<?,?>)service.withdraw(customer,amount("1"));
        assertEquals("0.00",next.get("bonusDeducted"));
        assertEquals(10000,store.lock(buyer).bonus());
    }

    @Test
    void cumulativeThresholdIgnoresFailedRequestsAndChecksLedger() {
        recharge("gift","1000");
        var check=new WalletReconciliationService(store);
        var first=(Map<?,?>)service.withdraw(customer,amount("149.99"));
        service.reconcile((String)first.get("id"),true);
        assertEquals(10000,store.lock(buyer).bonus());
        var second=(Map<?,?>)service.withdraw(customer,amount("0.01"));
        assertEquals(0,store.lock(buyer).bonus());
        assertTrue(check.check(buyer).isEmpty());
        service.reconcile((String)second.get("id"),false);
        assertEquals(10000,store.lock(buyer).bonus());
        assertTrue(check.check(buyer).isEmpty());
        var retry=(Map<?,?>)service.withdraw(customer,amount("0.01"));
        service.reconcile((String)retry.get("id"),true);
        assertEquals(0,store.lock(buyer).bonus());
        assertTrue(check.check(buyer).isEmpty());
        db.update("UPDATE wallets SET principal=principal+1 WHERE id=?",buyer);
        assertEquals(java.util.List.of("本金与分录不符"),check.check(buyer));
    }

    @Test
    void exactForfeitConfirmationRequiredAndRecorded() {
        recharge("gift","1000");
        db.update("UPDATE wallets SET principal=0 WHERE id=?",buyer);
        assertEquals("BONUS_CONFIRMATION_REQUIRED",assertThrows(BusinessException.class,
                ()->service.close("CUSTOMER",1)).code());
        assertThrows(BusinessException.class,()->service.close("CUSTOMER",1,"99.00"));
        assertEquals(10000,store.lock(buyer).bonus());
        service.close("CUSTOMER",1,"100.00");
        assertEquals(10000,db.queryForObject("SELECT amount FROM wallet_transactions WHERE kind='BONUS_FORFEIT'",Long.class));
        assertEquals(0,db.queryForObject("SELECT SUM(reward_left) FROM wallet_lots",Long.class));
    }

    @Test
    void insufficientBonusUsesOnlyPrincipal() {
        var wallet=store.lock(buyer);
        wallet.credit(10000,4499);
        assertEquals(new VirtualWallet.Split(10000,0,0),wallet.purchase(10000));
        assertEquals(4499,wallet.bonus());
    }

    @Test
    void bonusCapRoundsDownAndCannotSubstituteForMissingPrincipal() {
        var wallet = store.lock(buyer);
        wallet.credit(55,1000);
        assertThrows(BusinessException.class, () -> wallet.purchase(101));
        assertEquals(55,wallet.principal());
        assertEquals(1000,wallet.bonus());
        assertEquals(new VirtualWallet.Split(55,45,0),wallet.purchase(100));
        assertEquals(0,VirtualWallet.bonusLimit(2));
        assertEquals(1,VirtualWallet.bonusLimit(3));
    }

    @ParameterizedTest
    @CsvSource({"999.99,0", "1000,10000", "1500,10000", "1999.99,10000", "2000,20000", "100000,1000000"})
    void rechargeAwardsEachFullThreshold(String amount, long expectedCents) {
        var result = (Map<?, ?>) recharge("multiple", amount);
        recharge("multiple", amount);
        assertEquals(WalletData.money(expectedCents), result.get("bonusAmount"));
        assertEquals(expectedCents, store.lock(buyer).bonus());
        assertEquals(expectedCents, db.queryForObject("SELECT SUM(reward) FROM wallet_lots", Long.class));
        assertEquals(expectedCents, db.queryForObject(
                "SELECT COALESCE(SUM(amount),0) FROM wallet_transactions WHERE kind='BONUS'", Long.class));
    }

    @Test
    void customThresholdDoesNotCarryRemaindersAcrossRecharges() {
        db.update("UPDATE wallet_rules SET threshold_cents=25000,bonus_cents=3000");
        recharge("a","700");
        recharge("b","50");
        assertEquals(6000,store.lock(buyer).bonus());
    }

    @Test
    void withdrawalUsesSpentLotAndReversesOnce() {
        recharge("a","1000");
        recharge("b","2000");
        assertEquals(30000,store.lock(buyer).bonus());
        db.update("UPDATE wallet_rules SET fee_bps=100");
        db.update("INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit) VALUES(1,'tx',1,10000,5500,4500,0)");
        var w = store.lock(buyer);
        var split = w.purchase(10000);
        store.save(w);
        store.spendBonus(buyer,1,split.reward());
        db.update("UPDATE wallet_payments SET bonus_group=? WHERE order_id=1",store.pool.current(buyer));
        var result = (Map<?,?>)service.withdraw(customer,amount("1200"));
        assertEquals("1188.00",result.get("netAmount"));
        assertEquals("0.00",result.get("bonusDeducted"));
        assertEquals(25500,store.lock(buyer).bonus());
        assertEquals(120000,store.lock(buyer).frozen());
        service.reconcile((String)result.get("id"),false);
        service.reconcile((String)result.get("id"),false);
        assertEquals(0,store.lock(buyer).frozen());
        assertEquals(294500,store.lock(buyer).principal());
        assertEquals(25500,store.lock(buyer).bonus());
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

    @Test
    void refundWindowExcludesExactlyFortyEightHours() {
        store.record("SETTLEMENT_RELEASE",100,seller,seller,"1","payment");
        var cutoff = store.clock.instant().plus(Duration.ofHours(48));
        RefundWindow.checkApplication(store,"payment",cutoff.minusNanos(1));
        assertThrows(BusinessException.class,()->RefundWindow.checkApplication(store,"payment",cutoff));
        assertThrows(BusinessException.class,()->RefundWindow.checkApplication(store,"missing",cutoff));
    }

    @Test
    void customerCannotCloseWithUnfinishedOrderMoneyOrDebt() {
        db.update("UPDATE orders SET status='CREATED' WHERE id=1");
        assertThrows(BusinessException.class,()->service.close("CUSTOMER",1));
        db.update("UPDATE orders SET status='COMPLETED' WHERE id=1");
        db.update("UPDATE wallets SET principal=1 WHERE id=?",buyer);
        assertThrows(BusinessException.class,()->service.close("CUSTOMER",1));
        db.update("UPDATE wallets SET principal=0,vip=true,credit_limit=10000 WHERE id=?",buyer);
        borrow(1,10000);
        assertThrows(BusinessException.class,()->service.close("CUSTOMER",1));
        assertEquals("ACTIVE",store.lock(buyer).status());
    }

    @Test
    void merchantShortfallIsDebitedOnceAndLaterIncomeOffsetsDebt() {
        recharge("bonus","1000");
        var w = store.lock(buyer);
        w.purchase(10000);
        store.save(w);
        db.update("INSERT INTO wallet_payments(order_id,tx_id,merchant_id,paid,principal,bonus,credit) VALUES(1,'tx',1,10000,5500,4500,0)");
        store.spendBonus(buyer,1,4500);
        var checkout = mock(CheckoutService.class);
        var order = mock(Order.class);
        when(order.getStatus()).thenReturn("COMPLETED");
        when(order.getPaymentStatus()).thenReturn("PAID");
        when(checkout.order(1,1)).thenReturn(order);
        when(checkout.payment(1)).thenReturn(store.one("SELECT * FROM wallet_payments"));
        var points = mock(PointRefundService.class);
        var refunds = new WalletRefundService(store,checkout,points,credit,json);
        store.record("SETTLEMENT_RELEASE",10000,seller,seller,"1","tx");
        var row = (Map<?,?>)refunds.apply(1,1,json.createObjectNode().put("reason","test").put("amount","100"));
        var id = (String)row.get("refundId");
        var body = json.createObjectNode().put("status","APPROVED");
        when(points.adjustForRefund(any())).thenReturn(new PointRefundService.Adjustment(0,0,
                WalletData.yuan(0),WalletData.yuan(0),WalletData.yuan(10000)));
        refunds.approve(commands,merchant,id,"retry",body);
        refunds.approve(commands,merchant,id,"retry",body);
        assertEquals(-10000,store.lock(seller).principal());
        assertEquals("0.00",credit.view(store.lock(seller)).get("withdrawableAmount"));
        assertThrows(BusinessException.class,()->service.withdraw(merchant,amount("1")));
        assertThrows(BusinessException.class,()->service.close("MERCHANT",1));
        service.recharge(merchant,amount("100"));
        assertEquals(10000,store.lock(buyer).bonus());
        assertEquals(10000,db.queryForObject("SELECT reward_left FROM wallet_lots WHERE wallet_id=?",Long.class,buyer));
        assertEquals(0,store.lock(seller).principal());
    }

    private void borrow(long order, long value) {
        var wallet = store.lock(buyer);
        credit.borrow(wallet,order,wallet.purchase(value).credit());
        store.save(wallet);
    }

    @Test
    void defaultTermAndEarlySettlementRewardArePerOrderAndIdempotent() {
        db.update("UPDATE wallets SET vip=true,credit_limit=10000 WHERE id=?",buyer);
        borrow(1,10000);
        assertEquals(Instant.parse("2027-01-18T00:00:00Z"),credit.view(store.lock(buyer)).get("nextDueAt"));
        assertThrows(BusinessException.class,()->service.debt(merchant,1));
        recharge("fund","100");
        var partial = (Map<?,?>) service.repay(customer,amount("95"));
        assertEquals("0.00",partial.get("creditIncrease"));
        assertEquals("95.00",credit.view(store.lock(buyer)).get("availableCredit"));
        var body = amount("5");
        var result = (Map<?,?>)commands.run(customer,"repay","final",body,()->service.repay(customer,body));
        assertEquals("5.00",result.get("creditIncrease"));
        commands.run(customer,"repay","final",body,()->service.repay(customer,body));
        var summary = credit.view(store.lock(buyer));
        assertEquals("105.00",summary.get("availableCredit"));
        assertEquals("100.00",summary.get("baseCreditLimit"));
        assertEquals("0.00",summary.get("availableAmount"));
        assertEquals("0.00",summary.get("totalRepaymentAmount"));
        assertEquals("SETTLED",((Map<?,?>)service.debt(customer,1)).get("status"));
    }

    @Test
    void rewardIsBoundedByBaseLimitAndDoesNotCompound() {
        db.update("UPDATE wallets SET vip=true,credit_limit=10000 WHERE id=?",buyer);
        for (int i=1; i<=5; i++) {
            borrow(i,10000);
            recharge("cash"+i,"100");
            service.repay(customer,amount("100"));
        }
        assertEquals(12000,store.lock(buyer).limit());
        assertEquals(2000,db.queryForObject("SELECT SUM(reward_granted) FROM wallet_debts",Long.class));
    }

    @Test
    void multiOrderRepaymentAccruesOnlyOverduePrincipalAndRewardsOnlyEarlySettlement() {
        db.update("UPDATE wallets SET vip=true,credit_limit=20000,daily_bps=100 WHERE id=?",buyer);
        borrow(1,10000);
        db.update("UPDATE wallet_debts SET charged_through=DATE '2026-12-17',due_at=TIMESTAMP '2026-12-17 12:00:00'");
        borrow(2,5000);
        var summary = (Map<?,?>)service.summary(customer);
        assertEquals("152.00",summary.get("totalRepaymentAmount"));
        assertEquals("102.00",summary.get("overdueAmount"));
        assertEquals("50.00",summary.get("unexpiredPrincipal"));
        assertEquals("100.00",summary.get("overduePrincipal"));
        assertEquals("OVERDUE",((Map<?,?>)service.debt(customer,1)).get("status"));
        recharge("cash","152");
        var first = (Map<?,?>)service.repay(customer,amount("102"));
        assertEquals("2.00",first.get("interestPaid"));
        assertEquals("0.00",first.get("creditIncrease"));
        var second = (Map<?,?>)service.repay(customer,amount("50"));
        assertEquals("2.50",second.get("creditIncrease"));
        assertEquals(20250,store.lock(buyer).limit());
    }

    @Test
    void refundDoesNotReimburseInterestOrRewardDebtCancellation() {
        db.update("UPDATE wallets SET vip=true,credit_limit=10000,daily_bps=100 WHERE id=?",buyer);
        borrow(1,10000);
        db.update("UPDATE wallet_debts SET charged_through=DATE '2026-12-17',due_at=TIMESTAMP '2026-12-17 12:00:00'");
        var w = store.lock(buyer);
        credit.accrue(w);
        assertEquals(0,credit.cancelDebt(w,1,10000));
        store.save(w);
        assertEquals("2.00",credit.view(w).get("totalRepaymentAmount"));
        assertThrows(BusinessException.class,()->service.close("CUSTOMER",1));
        recharge("cash","2");
        service.repay(customer,amount("2"));
        assertEquals(0,store.lock(buyer).creditReward());
        assertEquals(0,store.lock(buyer).principal());
    }

    @Test
    void settlementExactlyAtDueTimeHasNeitherInterestNorReward() {
        db.update("UPDATE wallets SET vip=true,credit_limit=10000,daily_bps=100 WHERE id=?",buyer);
        borrow(1,10000);
        db.update("UPDATE wallet_debts SET due_at=?,charged_through=DATE '2026-12-19'",
                java.sql.Timestamp.from(Instant.parse("2026-12-19T00:00:00Z")));
        recharge("cash","100");
        var result = (Map<?,?>) service.repay(customer,amount("100"));
        assertEquals("0.00",result.get("creditIncrease"));
        assertEquals("0.00",result.get("interestPaid"));
    }

    @Test
    void refundAfterSettlementReturnsOnlyBorrowedPrincipal() {
        db.update("UPDATE wallets SET vip=true,credit_limit=10000,daily_bps=100 WHERE id=?",buyer);
        borrow(1,10000);
        db.update("UPDATE wallet_debts SET charged_through=DATE '2026-12-17',due_at=TIMESTAMP '2026-12-17 12:00:00'");
        recharge("cash","102");
        var result = (Map<?,?>) service.repay(customer,amount("102"));
        assertEquals("2.00",result.get("interestPaid"));
        var wallet = store.lock(buyer);
        assertEquals(10000,credit.cancelDebt(wallet,1,10000));
        assertEquals(0,wallet.creditReward());
    }
}
