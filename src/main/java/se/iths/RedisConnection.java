package se.iths;
// Ansluter till Redis

import redis.clients.jedis.Jedis;

public class RedisConnection {

    public static Jedis connect() {

        return new Jedis("localhost", 6379);
    }
}
