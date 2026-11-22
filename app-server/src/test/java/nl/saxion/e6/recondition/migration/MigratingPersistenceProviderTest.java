package nl.saxion.e6.recondition.migration;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.spi.PersistenceUnitInfo;

import java.util.Map;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;

class MigratingPersistenceProviderTest {
    @Test
    void migratesBeforeCreatingEntityManagerFactory() {
        PersistenceUnitInfo info = mock(PersistenceUnitInfo.class);
        DataSource dataSource = mock(DataSource.class);
        EntityManagerFactory factory = mock(EntityManagerFactory.class);
        when(info.getJtaDataSource()).thenReturn(dataSource);
        var provider = new TestProvider(factory);

        assertSame(factory, provider.createContainerEntityManagerFactory(info, Map.of()));
        org.junit.jupiter.api.Assertions.assertEquals("migrate bootstrap", provider.calls);
    }

    @Test
    void migrationFailurePreventsBootstrap() {
        PersistenceUnitInfo info = mock(PersistenceUnitInfo.class);
        when(info.getJtaDataSource()).thenReturn(mock(DataSource.class));
        var provider = new TestProvider(null);
        provider.fail = true;

        assertThrows(IllegalStateException.class, () -> provider.createContainerEntityManagerFactory(info, Map.of()));
        org.junit.jupiter.api.Assertions.assertEquals("migrate", provider.calls);
    }

    @Test
    void missingDatasourcePreventsBootstrap() {
        var provider = new TestProvider(null);
        assertThrows(NullPointerException.class, () -> provider.createContainerEntityManagerFactory(mock(PersistenceUnitInfo.class), Map.of()));
        org.junit.jupiter.api.Assertions.assertEquals("", provider.calls);
    }

    private static class TestProvider extends MigratingPersistenceProvider {
        private final EntityManagerFactory factory;
        private String calls = "";
        private boolean fail;

        TestProvider(EntityManagerFactory factory) {
            this.factory = factory;
        }

        @Override
        void migrate(DataSource dataSource) {
            calls = "migrate";
            if (fail) {
                throw new IllegalStateException("migration failed");
            }
        }

        @Override
        EntityManagerFactory bootstrap(PersistenceUnitInfo info, Map properties) {
            calls += " bootstrap";
            return factory;
        }
    }
}