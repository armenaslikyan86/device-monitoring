package dev.monitoring.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import dev.monitoring.domain.Device;
import dev.monitoring.exception.AttributesTooLargeException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Repository
public class DeviceRepository {
    private static final String SELECT = "select id, name, type, location, attributes, status from devices";
    private final JdbcClient db;
    private final JsonMapper json;

    public DeviceRepository(JdbcClient db, JsonMapper json) {
        this.db = db;
        this.json = json;
    }

    public void insert(Device device, byte[] tokenHash) {
        db.sql("""
                insert into devices (id, name, type, location, attributes, status, token_hash)
                values (?, ?, ?, ?, ?, ?, ?)
                """)
                .params(device.id(), device.name(), device.type(), device.location(),
                        encodeAttributes(device), device.status().name(), tokenHash)
                .update();
    }

    public Optional<UUID> findIdByTokenHash(byte[] tokenHash) {
        return db.sql("select id from devices where token_hash = ?")
                .param(tokenHash).query(UUID.class).optional();
    }

    public boolean existsById(UUID id) {
        return db.sql("select exists(select 1 from devices where id = ?)")
                .param(id).query(Boolean.class).single();
    }

    public Optional<Device> findById(UUID id) {
        return db.sql(SELECT + " where id = ?").param(id).query(this::mapDevice).optional();
    }

    public List<Device> findAll(int limit, int offset) {
        return db.sql(SELECT + " order by name, id limit ? offset ?")
                .params(limit, offset).query(this::mapDevice).list();
    }

    public Optional<Device.Status> lockStatus(UUID id) {
        return db.sql("select status from devices where id = ? for update")
                .param(id).query(Device.Status.class).optional();
    }

    public void updateDetails(Device device) {
        db.sql("update devices set name = ?, type = ?, location = ?, attributes = ? where id = ?")
                .params(device.name(), device.type(), device.location(), encodeAttributes(device), device.id())
                .update();
    }

    public void deactivate(UUID id) {
        db.sql("update devices set status = 'INACTIVE' where id = ?").param(id).update();
    }

    private Device mapDevice(ResultSet row, int index) throws SQLException {
        return new Device(row.getObject("id", UUID.class), row.getString("name"), row.getString("type"),
                row.getString("location"), json.readValue(row.getString("attributes"), new TypeReference<>() {}),
                Device.Status.valueOf(row.getString("status")));
    }

    private String encodeAttributes(Device device) {
        String encoded = json.writeValueAsString(device.attributes());
        if (encoded.length() > 8192) {
            throw new AttributesTooLargeException();
        }
        return encoded;
    }
}
