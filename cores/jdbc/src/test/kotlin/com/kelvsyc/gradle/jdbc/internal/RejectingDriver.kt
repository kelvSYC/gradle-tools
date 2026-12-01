package com.kelvsyc.gradle.jdbc.internal

import java.sql.Connection
import java.sql.Driver
import java.sql.DriverPropertyInfo
import java.util.Properties
import java.util.logging.Logger

/** A driver that accepts no URL, to put ahead of a real driver on an isolated classpath. */
class RejectingDriver : Driver {
    override fun connect(url: String?, info: Properties?): Connection? = null
    override fun acceptsURL(url: String?): Boolean = false
    override fun getPropertyInfo(url: String?, info: Properties?): Array<DriverPropertyInfo> = emptyArray()
    override fun getMajorVersion(): Int = 1
    override fun getMinorVersion(): Int = 0
    override fun jdbcCompliant(): Boolean = false
    override fun getParentLogger(): Logger = Logger.getLogger(RejectingDriver::class.java.name)
}
