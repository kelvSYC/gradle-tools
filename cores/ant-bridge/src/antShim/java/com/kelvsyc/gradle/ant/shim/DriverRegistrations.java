package com.kelvsyc.gradle.ant.shim;

import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import java.util.function.ToIntFunction;

/**
 * Finds, and optionally deregisters, the {@link DriverManager} registrations of drivers loaded by this class's own
 * class loader. {@code AntRuntimeClassLoader} defines this class inside each Ant class loader, like every shim class:
 * {@code DriverManager} only lets a caller see and deregister drivers its own class loader can load, so this code must
 * run from inside that loader. Plain Java on purpose: the isolated loader has no Kotlin standard library. A copy of
 * the jdbc core's {@code DriverRegistrations}; keep the two in step.
 */
public final class DriverRegistrations implements ToIntFunction<Boolean> {
    public DriverRegistrations() {
    }

    /**
     * Counts the registered drivers loaded by this class's class loader and, if {@code deregister} is true,
     * deregisters them.
     */
    @Override
    public int applyAsInt(Boolean deregister) {
        ClassLoader own = DriverRegistrations.class.getClassLoader();
        int found = 0;
        for (Driver driver : Collections.list(DriverManager.getDrivers())) {
            if (driver.getClass().getClassLoader() == own) {
                found++;
                if (deregister) {
                    deregister(driver);
                }
            }
        }
        return found;
    }

    private static void deregister(Driver driver) {
        try {
            DriverManager.deregisterDriver(driver);
        } catch (SQLException e) {
            throw new IllegalStateException("Could not deregister JDBC driver " + driver.getClass().getName(), e);
        }
    }
}
