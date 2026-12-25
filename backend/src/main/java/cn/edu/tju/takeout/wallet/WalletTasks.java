package cn.edu.tju.takeout.wallet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class WalletTasks {
    private final WalletService service;
    private final WalletStore store;
    private final String outcome;
    private final WalletReconciliationService checks;

    WalletTasks(WalletService service,WalletStore store,WalletReconciliationService checks,@Value("${takeout.wallet.channel:SUCCESS}") String outcome) {
        this.service=service;
        this.checks=checks;
        this.store=store;
        this.outcome=outcome;
    }

    @Scheduled(fixedDelayString="${takeout.wallet.poll-ms:3000}")
    public void settle() {
        if (!"SUCCESS".equals(outcome) && !"FAILED".equals(outcome)) return;
        for (String request:store.db.queryForList("""
                SELECT id FROM wallet_withdrawals WHERE status='PENDING' ORDER BY created_at LIMIT 50
                """,String.class)) {
            try {
                service.reconcile(request,"SUCCESS".equals(outcome));
            } catch (RuntimeException ex) {
                org.slf4j.LoggerFactory.getLogger(getClass()).error("提现 {} 结算任务失败",request,ex);
            }
        }
    }

    @Scheduled(initialDelayString="${takeout.wallet.check-ms:300000}",fixedDelayString="${takeout.wallet.check-ms:300000}")
    public void reconcileBalances() {
        for (String id:store.db.queryForList("SELECT id FROM wallets ORDER BY id",String.class)) {
            try {
                checks.check(id);
            } catch (RuntimeException ex) {
                org.slf4j.LoggerFactory.getLogger(getClass()).error("钱包 {} 对账任务失败",id,ex);
            }
        }
    }

    @Scheduled(fixedDelay=60000)
    public void interest() {
        for (String wallet:store.db.queryForList("""
                SELECT DISTINCT wallet_id FROM wallet_debts WHERE outstanding>0 AND charged_through<?
                """,String.class,java.time.LocalDate.ofInstant(store.clock.instant(),java.time.ZoneOffset.UTC))) {
            try {
                service.accrue(wallet);
            } catch (RuntimeException ex) {
                org.slf4j.LoggerFactory.getLogger(getClass()).error("钱包 {} 计息任务失败",wallet,ex);
            }
        }
    }
}
