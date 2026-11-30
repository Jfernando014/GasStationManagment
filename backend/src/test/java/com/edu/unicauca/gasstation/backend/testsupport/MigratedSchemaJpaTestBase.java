package com.edu.unicauca.gasstation.backend.testsupport;

import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.AutonomyThresholdRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.InventoryAlertRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.ProductRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.StockMovementRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.AutonomyThresholdPersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.InventoryAlertPersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.ProductPersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.StockMovementPersistenceMapper;
import com.edu.unicauca.gasstation.backend.sales.domain.services.SalesTargetService;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.adapters.SalesTargetRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.sales.infrastructure.persistence.mappers.SalesTargetPersistenceMapper;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base of the persistence tests that run on the real schema: the migrations are applied, the seed data is not, and
 * Hibernate only validates the entities against it. Use this one for new persistence tests.
 *
 * <p>Every subclass shares one Spring context and one database: add the classes under test to the {@code @Import}
 * of this base and declare no Spring annotation, property or mock in the subclass. Each test is rolled back; a
 * class that has to commit empties the tables it writes before and after each test.
 */
@DataJpaTest(showSql = false, properties = {
        "server.port=0",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.flyway.locations=classpath:db/migration"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({
        AutonomyThresholdPersistenceMapper.class, AutonomyThresholdRepositoryAdapter.class,
        InventoryAlertPersistenceMapper.class, InventoryAlertRepositoryAdapter.class, ProductPersistenceMapper.class,
        ProductRepositoryAdapter.class, SalesTargetPersistenceMapper.class, SalesTargetRepositoryAdapter.class,
        SalesTargetService.class, StockMovementPersistenceMapper.class, StockMovementRepositoryAdapter.class})
public abstract class MigratedSchemaJpaTestBase {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.useDatabase(registry, "jpa_migrated_schema");
    }
}
