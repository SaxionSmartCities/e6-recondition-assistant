package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

import java.sql.SQLException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristicDeviceType;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristicDeviceTypeId;
import nl.saxion.e6.recondition.domain.RiskCharacteristicOverrideAction;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.ConfigurationVersionDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDao;
import nl.saxion.e6.recondition.repository.RiskCharacteristicDeviceTypeDao;

@ApplicationScoped
@Transactional
public class RiskCharacteristicService {
    @Inject
    private RiskCharacteristicDao risks;
    @Inject
    private ConfigurationVersionDao versions;
    @Inject
    private RiskCharacteristicDeviceTypeDao overrides;
    @Inject
    private DeviceFamilyDao families;
    @Inject
    private DeviceTypeDao types;

    public record RiskData(Long id, String code, String characteristic, String potentialHazard, String example) {
    }

    public record OverrideData(RiskData risk, RiskCharacteristicOverrideAction action) {
    }

    public List<RiskData> list() {
        return risks.listOrdered().stream().map(RiskCharacteristicService::data).toList();
    }

    public RiskData get(Long id) {
        return data(risk(id));
    }

    public RiskData create(String code, String characteristic, String potentialHazard, String example) {
        RiskCharacteristic risk = new RiskCharacteristic();
        updateFields(risk, code, characteristic, potentialHazard, example);
        try {
            risks.save(risk);
            risks.flush();
            return data(risk);
        } catch (RuntimeException e) {
            throw translateConflict(e);
        }
    }

    public RiskData update(Long id, String code, String characteristic, String potentialHazard, String example) {
        RiskCharacteristic risk = lockEditableRisk(id);
        if (code != null && !code.equals(risk.getCode())) {
            throw new BadRequestException("Risk characteristic code cannot be changed");
        }
        updateFields(risk, code, characteristic, potentialHazard, example);
        return data(risk);
    }

    public void delete(Long id) {
        RiskCharacteristic risk = lockEditableRisk(id);
        if (risks.isReferenced(id)) {
            throw conflict();
        }
        try {
            risks.remove(risk);
            risks.flush();
        } catch (RuntimeException e) {
            throw translateConflict(e);
        }
    }

    public List<RiskData> listFamily(Long familyId) {
        return family(familyId).getRiskCharacteristics().stream().map(RiskCharacteristicService::data)
                .sorted(Comparator.comparing(RiskData::code).thenComparing(RiskData::id)).toList();
    }

    public void associateFamily(Long familyId, Long riskId) {
        RiskCharacteristic risk = lockRisk(riskId);
        lockedFamily(familyId).getRiskCharacteristics().add(risk);
        flushChanges();
    }

    public void disassociateFamily(Long familyId, Long riskId) {
        RiskCharacteristic risk = lockRisk(riskId);
        lockedFamily(familyId).getRiskCharacteristics().remove(risk);
        flushChanges();
    }

    public List<OverrideData> listOverrides(Long typeId) {
        type(typeId);
        return overrides.listForType(typeId).stream()
                .map(o -> new OverrideData(data(o.getRiskCharacteristic()), o.getOverrideAction())).toList();
    }

    public void setOverride(Long typeId, Long riskId, RiskCharacteristicOverrideAction action) {
        if (action == null) {
            throw new BadRequestException("Override action is required");
        }
        validateId(typeId);
        RiskCharacteristic risk = lockRisk(riskId);
        DeviceType type = types.findForUpdate(typeId).orElseThrow(() -> missing("Device type", typeId));
        var id = new RiskCharacteristicDeviceTypeId(typeId, riskId);
        RiskCharacteristicDeviceType override = overrides.find(id).orElse(null);
        if (override == null) {
            override = new RiskCharacteristicDeviceType();
            override.setId(id);
            override.setDeviceType(type);
            override.setRiskCharacteristic(risk);
            override.setOverrideAction(action);
            overrides.save(override);
        } else {
            override.setOverrideAction(action);
        }
        flushChanges();
    }

    public void removeOverride(Long typeId, Long riskId) {
        validateId(typeId);
        lockRisk(riskId);
        types.findForUpdate(typeId).orElseThrow(() -> missing("Device type", typeId));
        overrides.find(new RiskCharacteristicDeviceTypeId(typeId, riskId)).ifPresent(overrides::remove);
        flushChanges();
    }

    public List<RiskData> resolveEffective(Long typeId) {
        DeviceType type = type(typeId);
        Map<Long, RiskData> effective = new HashMap<>();
        for (RiskCharacteristic risk : type.getDeviceFamily().getRiskCharacteristics()) {
            effective.put(risk.getId(), data(risk));
        }
        for (RiskCharacteristicDeviceType override : overrides.listForType(typeId)) {
            RiskData risk = data(override.getRiskCharacteristic());
            if (override.getOverrideAction() == RiskCharacteristicOverrideAction.INCLUDE) {
                effective.put(risk.id(), risk);
            } else {
                effective.remove(risk.id());
            }
        }
        return effective.values().stream().sorted(Comparator.comparing(RiskData::code).thenComparing(RiskData::id)).toList();
    }

    private RiskCharacteristic risk(Long id) {
        validateId(id);
        return risks.find(id).orElseThrow(() -> missing("Risk characteristic", id));
    }

    private RiskCharacteristic lockRisk(Long id) {
        validateId(id);
        return risks.findForUpdate(id).orElseThrow(() -> missing("Risk characteristic", id));
    }

    private RiskCharacteristic lockEditableRisk(Long id) {
        validateId(id);
        versions.lockPublicationGate();
        RiskCharacteristic risk = lockRisk(id);
        if (risks.isReferencedByPublishedHistory(id)) {
            throw conflict();
        }
        return risk;
    }

    private DeviceFamily family(Long id) {
        validateId(id);
        return families.find(id).orElseThrow(() -> missing("Device family", id));
    }

    private DeviceFamily lockedFamily(Long id) {
        validateId(id);
        return families.findForUpdate(id).orElseThrow(() -> missing("Device family", id));
    }

    private DeviceType type(Long id) {
        validateId(id);
        return types.find(id).orElseThrow(() -> missing("Device type", id));
    }

    private static NotFoundException missing(String kind, Long id) {
        return new NotFoundException(kind + ": " + id);
    }

    private static void validateId(Long id) {
        if (id == null || id <= 0) {
            throw new BadRequestException("Invalid identifier");
        }
    }

    public static boolean isDatabaseConflict(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                for (SQLException current = sql; current != null; current = current.getNextException()) {
                    if ("23505".equals(current.getSQLState()) || "23503".equals(current.getSQLState())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static WebApplicationException conflict() {
        return new WebApplicationException("Risk characteristic conflicts with existing data", Response.Status.CONFLICT);
    }

    private static RuntimeException translateConflict(RuntimeException error) {
        return isDatabaseConflict(error) ? conflict() : error;
    }

    private void flushChanges() {
        try {
            risks.flush();
        } catch (RuntimeException e) {
            throw translateConflict(e);
        }
    }

    private static RiskData data(RiskCharacteristic risk) {
        return new RiskData(risk.getId(), risk.getCode(), risk.getCharacteristic(), risk.getPotentialHazard(), risk.getExample());
    }

    private static void updateFields(RiskCharacteristic risk, String code, String characteristic, String potentialHazard, String example) {
        if (code == null || code.isBlank() || code.length() > 32
                || characteristic == null || characteristic.isBlank() || characteristic.length() > 255
                || (potentialHazard != null && potentialHazard.length() > 255)
                || (example != null && example.length() > 255)) {
            throw new BadRequestException("Invalid risk characteristic fields");
        }
        risk.setCode(code);
        risk.setCharacteristic(characteristic);
        risk.setPotentialHazard(potentialHazard);
        risk.setExample(example);
    }
}