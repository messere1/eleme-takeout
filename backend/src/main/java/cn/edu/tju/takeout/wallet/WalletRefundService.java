package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.BusinessException;
import cn.edu.tju.takeout.common.PageRequest;
import cn.edu.tju.takeout.points.PointRefundService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;

@Service
class WalletRefundService {
    private final WalletStore store;
    private final CheckoutService checkout;
    private final PointRefundService points;
    private final WalletCredit credit;
    private final ObjectMapper json;

    WalletRefundService(WalletStore store,CheckoutService checkout,PointRefundService points,
                        WalletCredit credit,ObjectMapper json) {
        this.store=store;
        this.checkout=checkout;
        this.points=points;
        this.credit=credit;
        this.json=json;
    }

    Object apply(long user,long orderId,JsonNode body) {
        long request=amount(body);
        String reason=text(body,"reason",255).trim();
        JsonNode evidence=body.hasNonNull("evidenceUrls")?body.get("evidenceUrls"):json.createArrayNode();
        if (!evidence.isArray() || evidence.size()>3) throw invalid("evidenceUrls");
        for (var url:evidence) {
            if (!url.isTextual() || url.asText().isBlank() || url.asText().length()>255) throw invalid("evidenceUrls");
        }
        var order=checkout.order(user,orderId);
        if (!"PAID".equals(order.getPaymentStatus())) throw BusinessException.conflict("订单未支付");
        var payment=checkout.payment(orderId);
        // 与注销串行。等待锁的时间也计入申请期限，受限钱包仍可退款。
        try {
            store.lockOrderWallets(user,number(payment,"merchant_id"));
        } catch (BusinessException ex) {
            if (!"RESOURCE_NOT_FOUND".equals(ex.code())) throw ex;
            throw BusinessException.conflict("交易一方钱包已注销或不存在，无法申请退款");
        }
        var appliedAt = store.clock.instant();
        if ("COMPLETED".equals(order.getStatus()))
            RefundWindow.checkApplication(store,(String)payment.get("tx_id"),appliedAt);
        long reserved=Objects.requireNonNull(store.db.queryForObject("""
                SELECT COALESCE(SUM(amount),0) FROM wallet_refunds WHERE order_id=? AND status<>'REJECTED'
                """,Long.class,orderId), "Missing refund total");
        if (request>number(payment,"paid")-reserved) throw BusinessException.conflict("超过可退款金额");
        var keys=new GeneratedKeyHolder();
        store.db.update(connection -> {
            var statement=connection.prepareStatement("""
                    INSERT INTO wallet_refunds(order_id,user_id,merchant_id,amount,reason,evidence,created_at)
                    VALUES(?,?,?,?,?,?,?)
                    """,new String[]{"id"});
            statement.setLong(1,orderId);
            statement.setLong(2,user);
            statement.setLong(3,number(payment,"merchant_id"));
            statement.setLong(4,request);
            statement.setString(5,reason);
            statement.setString(6,evidence.toString());
            statement.setTimestamp(7,java.sql.Timestamp.from(appliedAt));
            return statement;
        },keys);
        return view(find(Objects.requireNonNull(keys.getKey(), "Missing refund ID").longValue()));
    }

    private long parse(String id) {
        try { return Long.parseLong(id); }
        catch (NumberFormatException e) { throw BusinessException.notFound("退款申请不存在"); }
    }

    private Map<String,Object> find(long id) {
        return store.one("SELECT * FROM wallet_refunds WHERE id=?",id);
    }

    private Map<String,Object> view(Map<String,Object> r) {
        JsonNode evidence;
        try { evidence=json.readTree((String)r.get("evidence")); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw new IllegalStateException(e); }
        return fields("refundId",r.get("id").toString(),"orderId",r.get("order_id"),"status",r.get("status"),
                "amount",money(number(r,"amount")),"reason",r.get("reason"),"evidenceUrls",evidence,
                "walletRefundedAmount",money(number(r,"net")),"pointsReturned",r.get("returned_points"),
                "pointsRevoked",r.get("revoked_points"),"rewardRecoveredAmount",money(number(r,"recovered")),
                "recoveryCredit",money(number(r,"compensation")),"refundTransactionId",r.get("tx_id"),
                "createdAt",instant(r,"created_at"),"handledAt",instant(r,"handled_at"),"failureReason",r.get("failure_reason"));
    }

    private void authorize(UserPrincipal actor,Map<String,Object> row) {
        if ("ADMIN".equals(actor.role())) return;
        String column="MERCHANT".equals(actor.role())?"merchant_id":"user_id";
        if (actor.userId()!=number(row,column)) throw BusinessException.forbidden("无权访问退款申请");
    }

    Object detail(UserPrincipal actor,String id) {
        var row=find(parse(id));
        authorize(actor,row);
        return view(row);
    }

    Object list(UserPrincipal actor,Long order,String status,PageRequest page) {
        String source="wallet_refunds WHERE 1=1";
        List<Object> args=new ArrayList<>();
        if (!"ADMIN".equals(actor.role())) {
            source+="MERCHANT".equals(actor.role())?" AND merchant_id=?":" AND user_id=?";
            args.add(actor.userId());
        }
        if (order!=null) {
            if (order<=0) throw invalid("orderId");
            source+=" AND order_id=?";
            args.add(order);
        }
        if (status!=null) {
            if (!Set.of("APPROVED","REJECTED","PENDING").contains(status)) throw invalid("status");
            source+=" AND status=?";
            args.add(status);
        }
        return store.page(source,"created_at DESC,id DESC",args,page,this::view);
    }

    Object approve(WalletCommands commands,UserPrincipal actor,String id,String key,JsonNode body) {
        return commands.run(actor,"approve/"+id,key,body,()->decide(actor,id,body));
    }

    private Object decide(UserPrincipal actor,String id,JsonNode body) {
        if (!"ADMIN".equals(actor.role()) && !"MERCHANT".equals(actor.role()))
            throw BusinessException.forbidden("无权审批退款申请");
        String status=text(body,"status",12);
        if (!Set.of("APPROVED","REJECTED").contains(status)) throw invalid("status");
        long refund=parse(id);
        var first=find(refund);
        authorize(actor,first);
        long orderId=number(first,"order_id"),user=number(first,"user_id");
        var order=checkout.order(user,orderId);
        var row=store.one("SELECT * FROM wallet_refunds WHERE id=? FOR UPDATE",refund);
        if (!"PENDING".equals(row.get("status"))) throw BusinessException.conflict("申请已处理");
        if ("APPROVED".equals(status)) {
            settle(orderId,user,refund,number(row,"amount"),"COMPLETED".equals(order.getStatus()));
        }
        store.db.update("UPDATE wallet_refunds SET status=?,handled_at=?,failure_reason=NULL WHERE id=?",
                status,timestamp(store.clock.instant()),refund);
        if ("ADMIN".equals(actor.role())) store.audit(actor.userId(),"REFUND",id,status);
        return view(find(refund));
    }

    // 按累计原额计算每个来源的目标值，再取差额，避免分次舍入后超退。
    private VirtualWallet.Split portion(Map<String,Object> p,long total) {
        long paid=number(p,"paid"), borrowed=number(p,"credit");
        long debt=ratio(total,borrowed,paid);
        long reward=paid==borrowed?0:ratio(total-debt,number(p,"bonus"),paid-borrowed);
        return new VirtualWallet.Split(total-debt-reward,reward,debt);
    }

    private void settle(long order,long user,long refund,long amount,boolean completed) {
        var p=checkout.payment(order);
        long paid=number(p,"paid"),before=number(p,"refunded");
        if (before+amount>paid) throw BusinessException.conflict("超出可退款金额");
        var wallets = store.lockOrderWallets(user, number(p,"merchant_id"));
        var buyer = wallets.customer();
        var seller = wallets.merchant();
        if (completed) seller.refundSettledOrder(amount);
        else seller.unfreeze(amount);
        var change=points.adjustForRefund(new PointRefundService.RefundContext(user,order,refund,yuan(paid),yuan(amount)));
        var mall=store.db.queryForList("SELECT total_points,delivery_refunded FROM point_redemptions WHERE order_id=?",order);
        if (!mall.isEmpty()) {
            // 和积分服务使用同一个累计向下取整规则。过期积分也不能折算成配送费现金。
            var redemption=mall.get(0);
            long cumulative=before+amount;
            long pointShare=java.math.BigDecimal.valueOf(number(redemption,"total_points"))
                    .multiply(java.math.BigDecimal.valueOf(cumulative))
                    .divide(java.math.BigDecimal.valueOf(paid),0,java.math.RoundingMode.DOWN).longValueExact();
            long delivery=cumulative-pointShare-number(redemption,"delivery_refunded");
            store.save(seller);
            String tx=store.record("REFUND",amount-delivery,seller.id,"PLATFORM",""+refund,(String)p.get("tx_id"));
            store.postPrincipal(seller.id,tx,completed ? -(amount-delivery) : 0);
            if (delivery>0) {
                buyer.credit(delivery,0);
                String feeTx=store.record("DELIVERY_REFUND",delivery,seller.id,buyer.id,""+refund,tx);
                store.postPrincipal(buyer.id,feeTx,delivery);
                store.postPrincipal(seller.id,feeTx,completed ? -delivery : 0);
                store.db.update("UPDATE point_redemptions SET delivery_refunded=delivery_refunded+? WHERE order_id=?",delivery,order);
            }
            long compensation=cents(change.recoveryCredit());
            if (compensation>0) {
                buyer.credit(compensation,0);
                String correction=store.record("REFUND",compensation,"PLATFORM",buyer.id,"credit-"+refund,tx);
                store.postPrincipal(buyer.id,correction,compensation);
            }
            if (delivery+compensation>0) store.save(buyer);
            store.db.update("UPDATE wallet_payments SET refunded=refunded+? WHERE order_id=?",amount,order);
            store.db.update("UPDATE wallet_refunds SET net=?,compensation=?,returned_points=?,tx_id=? WHERE id=?",
                    delivery,compensation,change.pointsReturned(),tx,refund);
            return;
        }
        credit.accrue(buyer);
        var prev=portion(p,before);
        var next=portion(p,before+amount);
        long recovered=cents(change.rewardRecoveredAmount()), extra=cents(change.recoveryCredit());
        long cash=next.cash()-prev.cash(), reward=next.reward()-prev.reward(), debt=next.credit()-prev.credit();
        long cashOffset=Math.min(cash,recovered);
        long rewardOffset=Math.min(reward,recovered-cashOffset);
        long unpaidOffset=recovered-cashOffset-rewardOffset;
        cash+=credit.cancelDebt(buyer,order,debt-unpaidOffset);
        long bonusRefund = reward-rewardOffset;
        long asPrincipal = store.restoreBonus(order,bonusRefund);
        buyer.credit(cash-cashOffset+extra+asPrincipal,bonusRefund-asPrincipal);
        store.db.update("UPDATE wallet_payments SET refunded=refunded+? WHERE order_id=?",amount,order);
        long removed=store.pool.afterRefund(buyer.id,(String)p.get("bonus_group"));
        if (removed>0) {
            buyer.debit(0,removed);
            store.record("BONUS_RECOVERY",removed,buyer.id,"PLATFORM","refund-"+refund,(String)p.get("tx_id"));
        }
        store.save(seller);
        store.save(buyer);
        long net=cents(change.walletRefundedAmount());
        String tx=store.record("REFUND",net,seller.id,buyer.id,""+refund,(String)p.get("tx_id"));
        store.postPrincipal(buyer.id,tx,cash-cashOffset+extra+asPrincipal);
        store.postPrincipal(seller.id,tx,completed ? -amount : 0);
        if (recovered>0) store.record("REFUND",recovered,seller.id,"PLATFORM","recover-"+refund,tx);
        if (extra>0) store.record("REFUND",extra,"PLATFORM",buyer.id,"credit-"+refund,tx);
        store.db.update("""
                UPDATE wallet_refunds SET net=?,recovered=?,compensation=?,returned_points=?,revoked_points=?,tx_id=?
                WHERE id=?
                """,net,recovered,extra,change.pointsReturned(),change.pointsRevoked(),tx,refund);
    }
}
