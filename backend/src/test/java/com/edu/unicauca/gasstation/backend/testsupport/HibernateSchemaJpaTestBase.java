package com.edu.unicauca.gasstation.backend.testsupport;

import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.FuelPriceRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.FuelReceptionRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.GaugeTableRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.InspectionRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.ProductRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.TankMeasurementRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.adapters.TankRepositoryAdapter;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.FuelPricePersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.FuelReceptionPersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.GaugeTablePersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.InspectionPersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.ProductPersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.TankMeasurementPersistenceMapper;
import com.edu.unicauca.gasstation.backend.inventory.infrastructure.persistence.mappers.TankPersistenceMapper;
import com.edu.unicauca.gasstation.backend.shifts.infrastructure.persistence.adapters.RoleRepositoryImpl;
import com.edu.unicauca.gasstation.backend.shifts.infrastructure.persistence.adapters.ShiftAssignmentRepositoryImpl;
import com.edu.unicauca.gasstation.backend.shifts.infrastructure.persistence.adapters.ShiftCodeRepositoryImpl;
import com.edu.unicauca.gasstation.backend.shifts.infrastructure.persistence.mappers.ShiftCodePersistenceMapper;
import com.edu.unicauca.gasstation.backend.workers.infrastructure.persistence.adapters.WorkerRepositoryImpl;
import com.edu.unicauca.gasstation.backend.workers.infrastructure.persistence.mappers.WorkerPersistenceMapper;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base of the persistence tests that run on the schema Hibernate builds from the entities, without the migrations:
 * no database constraint that only a migration declares exists here. A new test belongs in
 * {@link MigratedSchemaJpaTestBase} unless it cannot run on the real schema.
 *
 * <p>Every subclass shares one Spring context: add the classes under test to the {@code @Import} of this base and
 * declare no Spring annotation, property or mock in the subclass. Each test is rolled back.
 */
@DataJpaTest(showSql = false, properties = {
        "server.port=0",
        "spring.jpa.hibernate.ddl-auto=create",
        "spring.flyway.enabled=false"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({
        FuelPricePersistenceMapper.class, FuelPriceRepositoryAdapter.class, FuelReceptionPersistenceMapper.class,
        FuelReceptionRepositoryAdapter.class, GaugeTablePersistenceMapper.class, GaugeTableRepositoryAdapter.class,
        InspectionPersistenceMapper.class, InspectionRepositoryAdapter.class, ProductPersistenceMapper.class,
        ProductRepositoryAdapter.class, RoleRepositoryImpl.class, ShiftAssignmentRepositoryImpl.class,
        ShiftCodePersistenceMapper.class, ShiftCodeRepositoryImpl.class, TankMeasurementPersistenceMapper.class,
        TankMeasurementRepositoryAdapter.class, TankPersistenceMapper.class, TankRepositoryAdapter.class,
        WorkerPersistenceMapper.class, WorkerRepositoryImpl.class})
public abstract class HibernateSchemaJpaTestBase {

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        SharedPostgres.useDatabase(registry, "jpa_hibernate_schema");
    }
}
