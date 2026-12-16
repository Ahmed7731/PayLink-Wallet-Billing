package com.paylink.billercatalog.infrastructure;

import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceType;
import com.paylink.billercatalog.application.CatalogStore;
import com.paylink.billercatalog.domain.Biller;
import com.paylink.billercatalog.domain.BillerService;
import com.paylink.billercatalog.domain.ServiceField;
import com.paylink.common.Money;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Biller catalog storage in PostgreSQL (tables biller, biller_service and biller_service_field).
 */
@Repository
public class JdbcCatalogStore implements CatalogStore {

    private static final String BILLER_COLUMNS = "id, code, name, protocol_type, active";
    private static final String SERVICE_COLUMNS =
            "id, biller_id, name, service_type, min_amount, max_amount, active";
    private static final String FIELD_COLUMNS = "id, biller_service_id, field_name, label, format, required";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public JdbcCatalogStore(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transactionManager);
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        return tx.execute(status -> work.get());
    }

    @Override
    public Optional<Biller> findBiller(long billerId) {
        return jdbc.query("SELECT " + BILLER_COLUMNS + " FROM biller WHERE id = ?",
                (rs, rowNum) -> mapBiller(rs), billerId).stream().findFirst();
    }

    @Override
    public Optional<Biller> findBillerByCode(String code) {
        return jdbc.query("SELECT " + BILLER_COLUMNS + " FROM biller WHERE code = ?",
                (rs, rowNum) -> mapBiller(rs), code).stream().findFirst();
    }

    @Override
    public List<Biller> listBillers(boolean activeOnly) {
        String sql = "SELECT " + BILLER_COLUMNS + " FROM biller" + (activeOnly ? " WHERE active" : "")
                + " ORDER BY code";
        return jdbc.query(sql, (rs, rowNum) -> mapBiller(rs));
    }

    @Override
    public Biller insertBiller(Biller biller) {
        Long id = jdbc.queryForObject("INSERT INTO biller (code, name, protocol_type, active)"
                + " VALUES (?, ?, ?, ?) RETURNING id", Long.class, biller.code(), biller.name(),
                biller.protocolType().name(), biller.active());
        return new Biller(id, biller.code(), biller.name(), biller.protocolType(), biller.active());
    }

    @Override
    public Biller updateBiller(Biller biller) {
        jdbc.update("UPDATE biller SET name = ?, protocol_type = ?, active = ? WHERE id = ?", biller.name(),
                biller.protocolType().name(), biller.active(), biller.id());
        return biller;
    }

    @Override
    public Optional<BillerService> findService(long billerServiceId) {
        return jdbc.query("SELECT " + SERVICE_COLUMNS + " FROM biller_service WHERE id = ?",
                (rs, rowNum) -> mapService(rs), billerServiceId).stream().findFirst();
    }

    @Override
    public List<BillerService> listServices(Long billerId, boolean activeOnly) {
        String sql = "SELECT " + SERVICE_COLUMNS + " FROM biller_service WHERE 1 = 1"
                + (billerId == null ? "" : " AND biller_id = ?")
                + (activeOnly ? " AND active" : "") + " ORDER BY id";
        return billerId == null ? jdbc.query(sql, (rs, rowNum) -> mapService(rs))
                : jdbc.query(sql, (rs, rowNum) -> mapService(rs), billerId);
    }

    @Override
    public BillerService insertService(BillerService service) {
        Long id = jdbc.queryForObject("INSERT INTO biller_service (biller_id, name, service_type, min_amount,"
                + " max_amount, active) VALUES (?, ?, ?, ?, ?, ?) RETURNING id", Long.class, service.billerId(),
                service.name(), service.serviceType().name(), service.minAmount().amount(),
                service.maxAmount().amount(), service.active());
        return new BillerService(id, service.billerId(), service.name(), service.serviceType(),
                service.minAmount(), service.maxAmount(), service.active());
    }

    @Override
    public BillerService updateService(BillerService service) {
        jdbc.update("UPDATE biller_service SET name = ?, min_amount = ?, max_amount = ?, active = ? WHERE id = ?",
                service.name(), service.minAmount().amount(), service.maxAmount().amount(), service.active(),
                service.id());
        return service;
    }

    @Override
    public List<ServiceField> fieldsOf(long billerServiceId) {
        return jdbc.query("SELECT " + FIELD_COLUMNS + " FROM biller_service_field WHERE biller_service_id = ?"
                + " ORDER BY id", (rs, rowNum) -> mapField(rs), billerServiceId);
    }

    @Override
    public void replaceFields(long billerServiceId, List<ServiceField> fields) {
        inTransaction(() -> {
            jdbc.update("DELETE FROM biller_service_field WHERE biller_service_id = ?", billerServiceId);
            for (ServiceField field : fields) {
                jdbc.update("INSERT INTO biller_service_field (biller_service_id, field_name, label, format,"
                        + " required) VALUES (?, ?, ?, ?, ?)", billerServiceId, field.fieldName(), field.label(),
                        field.format(), field.required());
            }
            return null;
        });
    }

    private static Biller mapBiller(ResultSet rs) throws SQLException {
        return new Biller(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                ProtocolType.valueOf(rs.getString("protocol_type")), rs.getBoolean("active"));
    }

    private static BillerService mapService(ResultSet rs) throws SQLException {
        return new BillerService(rs.getLong("id"), rs.getLong("biller_id"), rs.getString("name"),
                ServiceType.valueOf(rs.getString("service_type")), Money.of(rs.getBigDecimal("min_amount")),
                Money.of(rs.getBigDecimal("max_amount")), rs.getBoolean("active"));
    }

    private static ServiceField mapField(ResultSet rs) throws SQLException {
        return new ServiceField(rs.getLong("id"), rs.getLong("biller_service_id"), rs.getString("field_name"),
                rs.getString("label"), rs.getString("format"), rs.getBoolean("required"));
    }
}
