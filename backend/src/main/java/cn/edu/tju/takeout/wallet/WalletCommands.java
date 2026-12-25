package cn.edu.tju.takeout.wallet;

import static cn.edu.tju.takeout.wallet.WalletData.*;
import cn.edu.tju.takeout.auth.UserPrincipal;
import cn.edu.tju.takeout.common.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class WalletCommands {
    private final WalletStore store;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    WalletCommands(WalletStore store,ObjectMapper json,TransactionTemplate tx) {
        this.store=store;
        this.json=json;
        this.tx=tx;
    }

    private Object canonicalize(JsonNode node) {
        if (node == null || node.isNull()) return null;
        if (node.isObject()) {
            Map<String, Object> sorted = new TreeMap<>();
            var fields = node.fields();
            while (fields.hasNext()) {
                var entry = fields.next();
                sorted.put(entry.getKey(), canonicalize(entry.getValue()));
            }
            return sorted;
        }
        if (node.isArray()) {
            List<Object> items = new ArrayList<>(node.size());
            for (var item : node) items.add(canonicalize(item));
            return items;
        }
        return json.convertValue(node, Object.class);
    }

    private String fingerprint(JsonNode body) {
        try {
            var sorted = canonicalize(body);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(sorted)));
        } catch (Exception e) {
            throw invalid("请求体");
        }
    }

    public Object run(UserPrincipal user,String operation,String key,JsonNode body,Supplier<Object> action) {
        if (key==null || !key.matches("[!-~]{1,128}")) throw invalid("Idempotency-Key");
        if (body==null || !body.isObject() || operation.length()>350) throw invalid("请求");
        String scope=user.role()+"/"+user.userId()+"/"+operation.length()+"/"+operation+"/"+key.length()+"/"+key;
        String hash=fingerprint(body);
        if (!running.add(scope)) throw conflict("REQUEST_IN_PROGRESS","请求处理中");
        try {
            return tx.execute(status -> {
                var prior=store.db.queryForList("SELECT * FROM wallet_requests WHERE scope_key=?",scope);
                if (!prior.isEmpty()) return replay(prior.get(0),hash);
                store.db.update("INSERT INTO wallet_requests(scope_key,fingerprint) VALUES(?,?)",scope,hash);
                Object result=action.get();
                try {
                    store.db.update("UPDATE wallet_requests SET result_json=? WHERE scope_key=?",
                            json.writeValueAsString(result),scope);
                } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
                    throw new IllegalStateException(e);
                }
                return result;
            });
        } catch (DuplicateKeyException e) {
            var prior=store.db.queryForList("SELECT * FROM wallet_requests WHERE scope_key=?",scope);
            if (prior.isEmpty()) throw BusinessException.conflict("业务记录已存在");
            return replay(prior.get(0),hash);
        } finally {
            running.remove(scope);
        }
    }

    private JsonNode replay(Map<String,Object> row,String hash) {
        if (!hash.equals(row.get("fingerprint"))) throw conflict("IDEMPOTENCY_CONFLICT","请求参数与首次提交不一致");
        String resultJson = (String) row.get("result_json");
        if (resultJson == null) throw conflict("REQUEST_IN_PROGRESS","请求处理中");
        try {
            return json.readTree(resultJson);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
