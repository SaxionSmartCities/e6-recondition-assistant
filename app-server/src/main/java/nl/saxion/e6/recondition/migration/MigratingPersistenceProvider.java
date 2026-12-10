package nl.saxion.e6.recondition.migration;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.spi.PersistenceUnitInfo;
import org.flywaydb.core.Flyway;
import org.hibernate.jpa.HibernatePersistenceProvider;

import javax.sql.DataSource;
import java.util.Map;
import java.util.Objects;

public class MigratingPersistenceProvider extends HibernatePersistenceProvider {
    @Override
    public EntityManagerFactory createContainerEntityManagerFactory(
            PersistenceUnitInfo info, Map properties) {
        migrate(Objects.requireNonNull(info.getJtaDataSource(), "JTA datasource is required"));
        return bootstrap(info, properties);
    }

    void migrate(DataSource dataSource) {
        var flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .failOnMissingLocations(true)
                .baselineOnMigrate(false)
                .cleanDisabled(true)
                .load();
//        flyway.clean();
        flyway.migrate();
    }

    EntityManagerFactory bootstrap(PersistenceUnitInfo info, Map properties) {
        return super.createContainerEntityManagerFactory(info, properties);
    }
}