package dev.systemdesignlab.shortener;

import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
class LinkRepository {
    private final JdbcTemplate jdbc;

    LinkRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final RowMapper<LinkRecord> MAPPER = (rs, i) -> {
        OffsetDateTime expiry = rs.getObject("expires_at", OffsetDateTime.class);
        return new LinkRecord(rs.getString("short_code"), rs.getString("long_url"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                expiry == null ? null : expiry.toInstant());
    };

    long nextId() {
        return jdbc.queryForObject("SELECT nextval('url_code_seq')", Long.class);
    }

    Optional<LinkRecord> insert(String code, String longUrl, Instant expiresAt) {
        return jdbc.query("""
                INSERT INTO urls (short_code, long_url, expires_at)
                VALUES (?, ?, ?)
                ON CONFLICT (short_code) DO NOTHING
                RETURNING short_code, long_url, created_at, expires_at
                """, ps -> {
            ps.setString(1, code);
            ps.setString(2, longUrl);
            if (expiresAt == null) ps.setNull(3, Types.TIMESTAMP_WITH_TIMEZONE);
            else ps.setObject(3, OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC));
        }, MAPPER).stream().findFirst();
    }

    Optional<LinkRecord> find(String code) {
        return jdbc.query("SELECT short_code, long_url, created_at, expires_at FROM urls WHERE short_code = ?",
                MAPPER, code).stream().findFirst();
    }
}
