package dev.monitoring;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Service
class Devices {
    @Schema(example = """
            {"name":"Warehouse-A Temp Sensor","type":"SENSOR","location":"Building 3","attributes":{"vendor":"Acme"}}
            """)
    record Details(@NotBlank @Size(max = 120) String name,
                   @NotBlank @Size(max = 50) String type,
                   @NotBlank @Size(max = 200) String location,
                   @Size(max = 50) Map<@NotBlank @Size(max = 80) String, Object> attributes) {}

    enum Status { ACTIVE, INACTIVE }

    record Device(UUID id, String name, String type, String location, Map<String, Object> attributes, Status status) {}

    record Registration(Device device, String deviceToken) {}

    private static final String SELECT = "select id, name, type, location, attributes, status from devices";
    private final JdbcClient db;
    private final JsonMapper json;

    Devices(JdbcClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    @Transactional
    Registration register(Details details) {
        UUID id = UUID.randomUUID();
        String token = ApiSecurity.newToken();
        db.sql("""
                insert into devices (id, name, type, location, attributes, status, token_hash)
                values (?, ?, ?, ?, ?, 'ACTIVE', ?)
                """).params(id, details.name(), details.type(), details.location(),
                attributes(details), ApiSecurity.hash(token)).update();
        return new Registration(get(id), token);
    }

    List<Device> list(int limit, int offset) {
        return db.sql(SELECT + " order by name, id limit ? offset ?")
                .params(limit, offset).query(this::map).list();
    }

    Device get(UUID id) {
        return db.sql(SELECT + " where id = ?").param(id).query(this::map).optional()
                .orElseThrow(Devices::missing);
    }

    @Transactional
    Device update(UUID id, Details details) {
        int updated = db.sql("update devices set name = ?, type = ?, location = ?, attributes = ? where id = ?")
                .params(details.name(), details.type(), details.location(), attributes(details), id).update();
        if (updated == 0) {
            throw missing();
        }
        return get(id);
    }

    @Transactional
    void deactivate(UUID id) {
        if (lock(id) == Status.ACTIVE) {
            db.sql("update devices set status = 'INACTIVE' where id = ?").param(id).update();
            db.sql("""
                    update alerts set closed_at = greatest(current_timestamp, opened_at)
                    where open_rule_id in (select id from rules where device_id = ?)
                    """).param(id).update();
        }
    }

    Status lock(UUID id) {
        return db.sql("select status from devices where id = ? for update").param(id)
                .query(Status.class).optional().orElseThrow(Devices::missing);
    }

    private Device map(ResultSet row, int index) throws SQLException {
        return new Device(row.getObject("id", UUID.class), row.getString("name"), row.getString("type"),
                row.getString("location"), json.readValue(row.getString("attributes"), new TypeReference<>() {}),
                Status.valueOf(row.getString("status")));
    }

    private String attributes(Details details) {
        String value = json.writeValueAsString(details.attributes() == null ? Map.of() : details.attributes());
        if (value.length() > 8192) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Attributes exceed 8192 characters");
        }
        return value;
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Device not found");
    }
}
