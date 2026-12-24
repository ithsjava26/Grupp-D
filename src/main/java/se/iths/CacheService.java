package se.iths;
// Hanterar cache, räknare och historik i Redis
import redis.clients.jedis.Jedis;
import redis.clients.jedis.params.SetParams;

import java.util.List;
import java.util.Set;

public class CacheService {

    private final Jedis jedis;

    public CacheService(Jedis jedis) {
        this.jedis = jedis;
    }

    public void save(String key, String value) {

        jedis.set(key, value, SetParams.setParams().ex(300));
    }

    public String get(String key) {
        return jedis.get(key);
    }

    public void delete(String key) {
        jedis.del(key);
    }

    public void invalidateCache() {
        Set<String> keys = jedis.keys("gruppd:fulltext:*");

        keys.addAll(jedis.keys("gruppd:vector:*"));

        for (String key : keys) {
            delete(key);
        }
    }

    public long incrementSearchCount() {
        return jedis.incr("gruppd:searchcount");
    }

    public void addSearchHistory(String query) {
        jedis.lpush("gruppd:history", query);
        jedis.ltrim("gruppd:history", 0, 9);
    }

    public List<String> getSearchHistory() {
        return jedis.lrange("gruppd:history", 0, -1);
    }
}
