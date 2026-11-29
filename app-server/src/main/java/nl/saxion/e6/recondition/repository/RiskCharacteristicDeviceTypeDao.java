package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.util.List;

import nl.saxion.e6.recondition.domain.entity.RiskCharacteristicDeviceType;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristicDeviceTypeId;

@ApplicationScoped
@Typed(RiskCharacteristicDeviceTypeDao.class)
public class RiskCharacteristicDeviceTypeDao
        extends AbstractDao<RiskCharacteristicDeviceType, RiskCharacteristicDeviceTypeId> {
    @Inject
    private EntityManager em;

    public RiskCharacteristicDeviceTypeDao() {
        super(RiskCharacteristicDeviceTypeId.class, RiskCharacteristicDeviceType.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public List<RiskCharacteristicDeviceType> listForType(Long typeId) {
        return em.createQuery(
                        "select o from RiskCharacteristicDeviceType o join fetch o.riskCharacteristic where o.deviceType.id = :typeId order by o.riskCharacteristic.code, o.riskCharacteristic.id",
                        RiskCharacteristicDeviceType.class)
                .setParameter("typeId", typeId)
                .getResultList();
    }
}