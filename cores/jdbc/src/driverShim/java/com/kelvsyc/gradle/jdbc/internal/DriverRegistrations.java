package com.kelvsyc.gradle.jdbc.internal;

import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Collections;
import java.util.function.ToIntFunction;

/**
 * Finds, and optionally deregisters, the {@link DriverManager} registrations of drivers loaded by this class's own
 * class loader. {@link IsolatedJdbcConnector} defines a copy of this class inside each isolated driver class loader:
 * {@code DriverManager} only lets a caller see and deregister drivers its own class loader can load, so this code must
 * run from inside that loader. Plain Java on purpose: the isolated loader has no Kotlin standard library. ant-bridge
 * has a copy ({@code com.kelvsyc.gradle.ant.shim.DriverRegistrations}); keep the two in step.
 */
final class DriverRegistrations implements ToIntFunction<Boolean> {
    DriverRegistrations() {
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
