# jdbc internals

How the jdbc core loads drivers and connects, for maintainers. Users want the [README](README.md).

## Isolated driver loading

`IsolatedJdbcConnector` (in `com.kelvsyc.gradle.jdbc.internal`) builds a `URLClassLoader` over the driver classpath
whose parent is the platform class loader: `java.sql` resolves, nothing of Gradle's, the plugin's or the build's is
visible, and the driver's own dependencies come from the driver classpath only. It finds drivers with
`ServiceLoader.load(Driver::class.java, loader)` and connects with the first that accepts the URL, through
`Driver.connect`.

`java.sql.DriverManager` is not used to connect: it hands out only drivers whose class the *caller's* class loader can
load, and the caller is plugin code that cannot see the isolated loader. Calling the driver directly sidesteps that,
and works the same on every work queue and in a `ValueSource`.

`JdbcConnections.withConnection` (internal) turns the settings of `JdbcConnectionParameters` into a connection: it
rejects `user`/`password` connection properties, resolves `passwordRef`, creates one connector, and closes the
connection before the connector, so the driver's classes stay loadable while the connection closes. Both
`AbstractJdbcWorkAction.execute()` and `AbstractJdbcValueSource.obtain()` go through it, so actions and value sources
connect, and clean up, identically; a value source cannot use the Worker API, and the connector never needed it.

## Deregistering drivers: `DriverRegistrations`

Loading a JDBC 4 driver class runs its static initializer, which registers an instance with `DriverManager`
(`DriverManager.registerDriver`). `DriverManager`'s registry is static, in the platform's `java.sql` module, and holds
those instances strongly. Without cleanup, every execution would leave its driver instance, and through it the whole
isolated class loader and every class it loaded, reachable for the life of the Gradle daemon or worker process.

`DriverManager.getDrivers()` and `DriverManager.deregisterDriver` apply the same caller check as `getConnection`: a
caller sees, and may deregister, only drivers its own class loader can load. So the cleanup has to run from a class
defined *inside* the isolated loader. `DriverRegistrations` is that class:

- It is plain Java, because the isolated loader has no Kotlin standard library. It lives in its own source set,
  `src/driverShim`, whose classes the build copies into the plugin jar as resources under `jdbc-driver-shim/`, renamed
  to `*.class.bin` (the pattern of ant-bridge's Ant shim): the plugin's own class loader never loads it as a class,
  it is not public API, and the main source set has no Java for the `javadoc` task to reject.
- The connector's loader (`DriverClassLoader`) reads those bytes from the plugin jar and defines the class with
  `defineClass`, then calls it through `java.util.function.ToIntFunction<Boolean>`, an interface both class
  loaders share.
- `close()` calls it to deregister every registered driver whose class came from the isolated loader, then closes the
  loader. `registeredDriverCount()` calls it without deregistering, for tests.

## Stopping driver threads

A thread a driver starts keeps its class loader alive as long as it runs (through its class, its `Runnable` and its
context class loader). Stopping such threads is driver-specific, so `DriverClassLoader.stopDriverThreads()` knows a
list of them (`THREAD_SHUTDOWNS`: a class name and a public static method that stops the thread) and, on `close()`,
after deregistering, calls the method of each listed class that the loader has already loaded (`findLoadedClass`, so
nothing is loaded or started by the cleanup). A failure is logged as a warning and does not fail the task.

The list holds MySQL Connector/J's `AbandonedConnectionCleanupThread`, in both its 8.0+ (`com.mysql.cj.jdbc`) and
5.1 (`com.mysql.jdbc`) packages. It calls `uncheckedShutdown()`: `checkedShutdown()` does nothing unless the calling
thread's context class loader is the driver's, which a Gradle worker thread's is not. `uncheckedShutdown()` is safe
because each class loader has its own copy of the class and of the thread. The test
(`IsolatedJdbcConnectorSpec`, "stops MySQL Connector/J's cleanup thread when closed") loads Connector/J without a
server: `ServiceLoader` loads it, which starts the thread, before reaching H2.

To support another driver, add its class and method to the list and a test that loads the driver and checks the
thread is gone after `close()`. ant-bridge cleans up its Ant class loaders the same way, with copies of
`DriverRegistrations` and of this list (see its [INTERNALS.md](../ant-bridge/INTERNALS.md#jdbc-drivers)); change
both. Drivers that keep `ThreadLocal`s on worker threads or register JMX beans are not
handled.
