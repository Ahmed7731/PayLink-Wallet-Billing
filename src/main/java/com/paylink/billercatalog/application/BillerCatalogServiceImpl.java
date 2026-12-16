package com.paylink.billercatalog.application;

import com.paylink.billercatalog.api.BillerCatalogService;
import com.paylink.billercatalog.api.BillerServiceView;
import com.paylink.billercatalog.api.BillerView;
import com.paylink.billercatalog.api.CreateBillerCommand;
import com.paylink.billercatalog.api.CreateServiceCommand;
import com.paylink.billercatalog.api.ProtocolType;
import com.paylink.billercatalog.api.ServiceFieldInput;
import com.paylink.billercatalog.api.ServiceFieldView;
import com.paylink.billercatalog.api.UpdateBillerCommand;
import com.paylink.billercatalog.api.UpdateServiceCommand;
import com.paylink.billercatalog.domain.Biller;
import com.paylink.billercatalog.domain.BillerService;
import com.paylink.billercatalog.domain.ServiceField;
import com.paylink.common.ApiException;
import com.paylink.common.Money;
import com.paylink.common.audit.AuditRecorder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * The catalog rules: what an admin may add or change, and what a customer may see (FR-6, FR-7).
 * It has no Spring code, so it can be tested without a database.
 */
public class BillerCatalogServiceImpl implements BillerCatalogService {

    /** The longest value the column bill_inquiry.input_values (VARCHAR(500)) can store. */
    private static final int INPUT_VALUES_LIMIT = 500;
    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{1,29}$");
    private static final Pattern FIELD_NAME = Pattern.compile("^[a-z][a-zA-Z0-9]{1,49}$");

    private final CatalogStore store;
    private final AuditRecorder audit;

    public BillerCatalogServiceImpl(CatalogStore store, AuditRecorder audit) {
        this.store = store;
        this.audit = audit;
    }

    @Override
    public BillerView createBiller(CreateBillerCommand command, String actor) {
        if (command.code() == null || !CODE.matcher(command.code().trim()).matches()) {
            throw ApiException.badRequest("INVALID_BILLER_CODE",
                    "The code must be 2 to 30 characters of A-Z, 0-9 or _ and start with a letter");
        }
        if (command.protocolType() == null) {
            throw ApiException.badRequest("INVALID_PROTOCOL", "The protocol type is required");
        }
        String code = command.code().trim();
        String name = requireName(command.name());
        if (store.findBillerByCode(code).isPresent()) {
            throw ApiException.conflict("BILLER_CODE_EXISTS", "A biller with the code " + code + " already exists");
        }
        return store.inTransaction(() -> {
            Biller saved = store.insertBiller(new Biller(0, code, name, command.protocolType(), true));
            audit.record("ADMIN", actor, "CREATE_BILLER", "biller", String.valueOf(saved.id()),
                    "New biller " + code);
            return toView(saved);
        });
    }

    @Override
    public BillerView updateBiller(long billerId, UpdateBillerCommand command, String actor) {
        Biller biller = requireBiller(billerId);
        String name = command.name() == null ? biller.name() : requireName(command.name());
        ProtocolType protocol = command.protocolType() == null ? biller.protocolType() : command.protocolType();
        Biller changed = new Biller(biller.id(), biller.code(), name, protocol, biller.active());
        return store.inTransaction(() -> {
            audit.record("ADMIN", actor, "UPDATE_BILLER", "biller", String.valueOf(billerId), "Biller details changed");
            return toView(store.updateBiller(changed));
        });
    }

    @Override
    public BillerView setBillerActive(long billerId, boolean active, String reason, String actor) {
        Biller biller = requireBiller(billerId);
        String why = requireReason(reason);
        Biller changed = new Biller(biller.id(), biller.code(), biller.name(), biller.protocolType(), active);
        return store.inTransaction(() -> {
            audit.record("ADMIN", actor, active ? "ENABLE_BILLER" : "DISABLE_BILLER", "biller",
                    String.valueOf(billerId), why);
            return toView(store.updateBiller(changed));
        });
    }

    @Override
    public List<BillerView> listBillers(boolean activeOnly) {
        return store.listBillers(activeOnly).stream().map(this::toView).toList();
    }

    @Override
    public BillerView getBiller(long billerId) {
        return toView(requireBiller(billerId));
    }

    @Override
    public BillerServiceView addService(long billerId, CreateServiceCommand command, String actor) {
        Biller biller = requireBiller(billerId);
        if (command.serviceType() == null) {
            throw ApiException.badRequest("INVALID_SERVICE_TYPE", "The service type is required");
        }
        String name = requireName(command.name());
        requireRange(command.minAmount(), command.maxAmount());
        List<ServiceFieldInput> fields = command.fields() == null ? List.of() : command.fields();
        List<ServiceField> newFields = toFields(0, fields);
        return store.inTransaction(() -> {
            BillerService saved = store.insertService(new BillerService(0, biller.id(), name,
                    command.serviceType(), command.minAmount(), command.maxAmount(), true));
            store.replaceFields(saved.id(), renumber(saved.id(), newFields));
            audit.record("ADMIN", actor, "CREATE_BILLER_SERVICE", "biller_service", String.valueOf(saved.id()),
                    "New service " + name + " of " + biller.code());
            return toView(saved, biller, newFields);
        });
    }

    @Override
    public BillerServiceView updateService(long billerServiceId, UpdateServiceCommand command, String actor) {
        BillerService service = requireService(billerServiceId);
        Biller biller = requireBiller(service.billerId());
        String name = command.name() == null ? service.name() : requireName(command.name());
        Money min = command.minAmount() == null ? service.minAmount() : command.minAmount();
        Money max = command.maxAmount() == null ? service.maxAmount() : command.maxAmount();
        requireRange(min, max);
        BillerService changed = new BillerService(service.id(), service.billerId(), name, service.serviceType(), min,
                max, service.active());
        return store.inTransaction(() -> {
            BillerService saved = store.updateService(changed);
            audit.record("ADMIN", actor, "UPDATE_BILLER_SERVICE", "biller_service",
                    String.valueOf(billerServiceId), "Service range is now " + min + " to " + max);
            return toView(saved, biller, store.fieldsOf(saved.id()));
        });
    }

    @Override
    public BillerServiceView setServiceActive(long billerServiceId, boolean active, String reason, String actor) {
        BillerService service = requireService(billerServiceId);
        Biller biller = requireBiller(service.billerId());
        String why = requireReason(reason);
        BillerService changed = new BillerService(service.id(), service.billerId(), service.name(),
                service.serviceType(), service.minAmount(), service.maxAmount(), active);
        return store.inTransaction(() -> {
            audit.record("ADMIN", actor, active ? "ENABLE_BILLER_SERVICE" : "DISABLE_BILLER_SERVICE",
                    "biller_service", String.valueOf(billerServiceId), why);
            return toView(store.updateService(changed), biller, store.fieldsOf(billerServiceId));
        });
    }

    @Override
    public List<BillerServiceView> listServices(Long billerId, boolean activeOnly) {
        return store.listServices(billerId, activeOnly).stream()
                .map(service -> toView(service, requireBiller(service.billerId()), store.fieldsOf(service.id())))
                .toList();
    }

    @Override
    public BillerServiceView getService(long billerServiceId) {
        BillerService service = requireService(billerServiceId);
        return toView(service, requireBiller(service.billerId()), store.fieldsOf(billerServiceId));
    }

    @Override
    public BillerServiceView requireActiveService(long billerServiceId) {
        BillerService service = requireService(billerServiceId);
        Biller biller = requireBiller(service.billerId());
        if (!biller.active() || !service.active()) {
            throw ApiException.conflict("SERVICE_NOT_AVAILABLE",
                    "The service " + biller.code() + " " + service.name() + " is not available");
        }
        return toView(service, biller, store.fieldsOf(billerServiceId));
    }

    @Override
    public String validateInputs(long billerServiceId, Map<String, String> inputs) {
        BillerService service = requireService(billerServiceId);
        List<ServiceField> fields = store.fieldsOf(billerServiceId);
        Map<String, String> given = inputs == null ? Map.of() : inputs;
        Set<String> known = new HashSet<>();
        List<String> parts = new ArrayList<>();
        for (ServiceField field : fields) {
            known.add(field.fieldName());
            String value = given.get(field.fieldName());
            if (value == null || value.isBlank()) {
                if (field.required()) {
                    throw ApiException.badRequest("FIELD_REQUIRED", "The field " + field.label() + " is required");
                }
                continue;
            }
            String trimmed = value.trim();
            if (field.format() != null && !Pattern.matches(field.format(), trimmed)) {
                throw ApiException.badRequest("FIELD_FORMAT",
                        "The field " + field.label() + " must look like " + field.format());
            }
            parts.add(field.fieldName() + "=" + trimmed);
        }
        for (String name : given.keySet()) {
            if (!known.contains(name)) {
                throw ApiException.badRequest("FIELD_UNKNOWN",
                        "The service " + service.name() + " has no field called " + name);
            }
        }
        String flattened = String.join("; ", parts);
        if (flattened.length() > INPUT_VALUES_LIMIT) {
            throw ApiException.badRequest("INPUTS_TOO_LONG", "The values of the service are too long");
        }
        return flattened;
    }

    private Biller requireBiller(long billerId) {
        return store.findBiller(billerId).orElseThrow(
                () -> ApiException.notFound("BILLER_NOT_FOUND", "Biller " + billerId + " does not exist"));
    }

    private BillerService requireService(long billerServiceId) {
        return store.findService(billerServiceId).orElseThrow(
                () -> ApiException.notFound("BILLER_SERVICE_NOT_FOUND",
                        "Biller service " + billerServiceId + " does not exist"));
    }

    private static String requireName(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("NAME_REQUIRED", "A name is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > 100) {
            throw ApiException.badRequest("NAME_TOO_LONG", "The name can have at most 100 characters");
        }
        return trimmed;
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("REASON_REQUIRED", "Say why the catalog entry changes");
        }
        return reason.trim();
    }

    private static void requireRange(Money min, Money max) {
        if (min == null || max == null) {
            throw ApiException.badRequest("RANGE_REQUIRED", "The minimum and the maximum amount are required");
        }
        if (min.isNegative()) {
            throw ApiException.badRequest("INVALID_RANGE", "The minimum amount cannot be negative");
        }
        if (max.isLessThan(min)) {
            throw ApiException.badRequest("INVALID_RANGE", "The maximum amount must be at least the minimum");
        }
    }

    private static List<ServiceField> toFields(long billerServiceId, List<ServiceFieldInput> inputs) {
        Set<String> names = new HashSet<>();
        List<ServiceField> fields = new ArrayList<>();
        for (ServiceFieldInput input : inputs) {
            if (input.fieldName() == null || !FIELD_NAME.matcher(input.fieldName().trim()).matches()) {
                throw ApiException.badRequest("INVALID_FIELD_NAME",
                        "A field name starts with a lower case letter and has only letters and digits");
            }
            String fieldName = input.fieldName().trim();
            if (!names.add(fieldName)) {
                throw ApiException.badRequest("DUPLICATE_FIELD", "The field " + fieldName + " is used twice");
            }
            String label = requireName(input.label());
            String format = input.format();
            if (format != null && !format.isBlank()) {
                try {
                    Pattern.compile(format);
                } catch (PatternSyntaxException e) {
                    throw ApiException.badRequest("INVALID_FIELD_FORMAT",
                            "The format of " + fieldName + " is not a valid regular expression");
                }
            } else {
                format = null;
            }
            fields.add(new ServiceField(0, billerServiceId, fieldName, label, format, input.required()));
        }
        return fields;
    }

    private static List<ServiceField> renumber(long billerServiceId, List<ServiceField> fields) {
        List<ServiceField> numbered = new ArrayList<>();
        for (ServiceField field : fields) {
            numbered.add(new ServiceField(field.id(), billerServiceId, field.fieldName(), field.label(),
                    field.format(), field.required()));
        }
        return numbered;
    }

    private BillerView toView(Biller biller) {
        List<BillerServiceView> services = store.listServices(biller.id(), false).stream()
                .map(service -> toView(service, biller, store.fieldsOf(service.id())))
                .toList();
        return new BillerView(biller.id(), biller.code(), biller.name(), biller.protocolType(), biller.active(),
                services);
    }

    private static BillerServiceView toView(BillerService service, Biller biller, List<ServiceField> fields) {
        List<ServiceFieldView> views = fields.stream()
                .map(f -> new ServiceFieldView(f.fieldName(), f.label(), f.format(), f.required()))
                .toList();
        return new BillerServiceView(service.id(), biller.id(), biller.code(), biller.name(), service.name(),
                service.serviceType(), service.minAmount(), service.maxAmount(), service.active(), views);
    }
}
