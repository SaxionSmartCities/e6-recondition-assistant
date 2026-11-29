package nl.saxion.e6.recondition.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.NoResultException;
import jakarta.transaction.Transactional;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import nl.saxion.e6.recondition.domain.entity.DeviceFamily;
import nl.saxion.e6.recondition.domain.entity.DeviceType;
import nl.saxion.e6.recondition.exceptions.BusinessException;
import nl.saxion.e6.recondition.filter.DeviceFamilyFilter;
import nl.saxion.e6.recondition.filter.DeviceTypeFilter;
import nl.saxion.e6.recondition.repository.DeviceFamilyDao;
import nl.saxion.e6.recondition.repository.DeviceTypeDao;
import nl.saxion.e6.recondition.utils.Cursor;
import nl.saxion.e6.recondition.utils.PagedResult;
import org.slf4j.Logger;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Optional;


/**
 * Stateless bean for the management of the Residences.
 * <p>
 * TODO: Security
 *
 * @author Jaap Reitsma
 *
 */

@ApplicationScoped
@Transactional(rollbackOn = BusinessException.class)
//@Logging
public class DeviceService implements Serializable {
    @Serial
    private static final long serialVersionUID = -3160993096687246228L;
    public static final Integer MAX_RESULTS = 1000;

    @SuppressWarnings("unused")
    @Inject
    private Logger log;

    @Inject
    private Validator validator;

    @Inject
    private DeviceFamilyDao deviceFamilyDao;

    @Inject
    private DeviceTypeDao deviceTypeDao;

    public DeviceFamily findDeviceFamily(long id) {
        return deviceFamilyDao.find(id).orElseThrow(() -> new NoResultException("DeviceFamily: " + id));
    }

    public List<String> listEuCategories(boolean useEu10, boolean standardOnly) {
        return deviceFamilyDao.listEuCategories(useEu10, standardOnly);
    }

    public PagedResult<DeviceFamily> getDeviceFamilies(String graphName, DeviceFamilyFilter filter, Cursor cursor) {
        cursor.validate(MAX_RESULTS, 0);
        var constraintViolations = validator.validate(filter);
        if (!constraintViolations.isEmpty()) {
            throw new ConstraintViolationException(constraintViolations);
        }
        PagedResult<Long> ids = deviceFamilyDao.listCountedCategories(filter, cursor);
        List<DeviceFamily> results = null;
        if (ids.getTotalCount() > 0) {
            // Get the actual data
            results = deviceFamilyDao.loadGraphs(ids.getData(), graphName, DeviceFamily::getId);
        }
        return new PagedResult<>(results, cursor, ids.getTotalCount());
    }

    public Optional<DeviceType> findDeviceType(Long id) {
        return deviceTypeDao.loadGraph(id, DeviceType.DEVICE_FAMILY);
    }

    public List<DeviceType> searchDeviceType(String contains) {
        return deviceTypeDao.searchDeviceTypeByDisplayName(contains);
    }

    public PagedResult<DeviceType> getDeviceTypes(String graphName, DeviceTypeFilter filter, Cursor cursor) {
        cursor.validate(MAX_RESULTS, 0);
        var constraintViolations = validator.validate(filter);
        if (!constraintViolations.isEmpty()) {
            throw new ConstraintViolationException(constraintViolations);
        }
        PagedResult<Long> ids = deviceTypeDao.listCountedDeviceTypes(filter, cursor);
        List<DeviceType> results = null;
        if (ids.getTotalCount() > 0) {
            // Get the actual data
            results = deviceTypeDao.loadGraphs(ids.getData(), graphName, DeviceType::getId);
        }
        return new PagedResult<>(results, cursor, ids.getTotalCount());
    }

}
