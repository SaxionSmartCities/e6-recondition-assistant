package nl.saxion.e6.recondition.repository;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import nl.saxion.e6.recondition.domain.ConfigVersionStateType;
import nl.saxion.e6.recondition.domain.entity.RiskCharacteristic;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
@Typed(RiskCharacteristicDao.class)
public class RiskCharacteristicDao extends AbstractDao<RiskCharacteristic, Long> {
    @Inject
    private EntityManager em;

    public RiskCharacteristicDao() {
        super(RiskCharacteristic.class);
    }

    @Override
    protected EntityManager getEntityManager() {
        return em;
    }

    public Optional<RiskCharacteristic> findForUpdate(Long id) {
        return Optional.ofNullable(em.find(RiskCharacteristic.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<RiskCharacteristic> listOrdered() {
        return em.createQuery("select r from RiskCharacteristic r order by r.characteristic, r.id", RiskCharacteristic.class)
                .getResultList();
    }

    public Optional<RiskCharacteristic> findByCode(String code) {
        return em.createQuery("select r from RiskCharacteristic r where r.code = :code", RiskCharacteristic.class)
                .setParameter("code", code)
                .getResultStream()
                .findFirst();
    }

    public boolean isReferenced(Long id) {
        return em.createQuery("select count(f) from DeviceFamily f join f.riskCharacteristics r where r.id = :id", Long.class)
                .setParameter("id", id).getSingleResult() > 0
                || em.createQuery("select count(o) from RiskCharacteristicDeviceType o where o.riskCharacteristic.id = :id", Long.class)
                .setParameter("id", id).getSingleResult() > 0;
    }

    public boolean isReferencedByPublishedHistory(Long id) {
        return !em.createQuery("select link.id from ConfigSectionRule link join link.rule rule join link.configurationSection section join section.configurationVersion version where rule.riskCharacteristic.id = :id and version.status in :states", Object.class)
                .setParameter("id", id)
                .setParameter("states", List.of(ConfigVersionStateType.PUBLISHED, ConfigVersionStateType.RETIRED))
                .setMaxResults(1).getResultList().isEmpty();
    }
}