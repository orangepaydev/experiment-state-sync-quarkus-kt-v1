package org.tcgl.experiment.hazel.service

import com.google.gson.Gson
import com.hazelcast.client.HazelcastClient
import com.hazelcast.client.config.ClientConfig
import com.hazelcast.config.Config
import com.hazelcast.config.NetworkConfig
import com.hazelcast.config.TcpIpConfig
import com.hazelcast.core.Hazelcast
import com.hazelcast.core.HazelcastInstance
import jakarta.inject.Singleton
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import org.eclipse.microprofile.config.inject.ConfigProperty
import org.jboss.logging.Logger

@Singleton
class HazelService {

    private val logger = Logger.getLogger(HazelService::class.java)
    private val lock = ReentrantLock()

    private val hazelcastInstance = AtomicReference<HazelcastInstance?>(null)
    private val hazelcastClient = AtomicReference<HazelcastInstance?>(null)
    private var state: ServiceState = ServiceState.STOPPED

    @ConfigProperty(name = "hazel.cluster.list") lateinit var hazelClusterList: String

    @ConfigProperty(name = "hazel.instance.name") lateinit var hazelInstanceName: String

    @ConfigProperty(name = "hazel.group.name") lateinit var hazelGroupName: String

    @ConfigProperty(name = "hazel.group.password") lateinit var hazelGroupPassword: String

    @ConfigProperty(name = "hazel.host.name") lateinit var hazelHostName: String

    @ConfigProperty(name = "hazel.host.port") var hazelHostPort: Int = 5701

    /** Service state enum to track the lifecycle of the Hazelcast service. */
    enum class ServiceState {
        STOPPED,
        INITIALIZING,
        RUNNING,
        SHUTTING_DOWN
    }

    /**
     * Initialize the Hazelcast instance with the configured settings. This method is thread-safe
     * and idempotent - it will not re-initialize if already running. This method should be called
     * during application startup.
     */
    fun initialize() {
        lock.withLock {
            when (state) {
                ServiceState.RUNNING -> {
                    logger.info("HazelService: Already running, skipping initialization")
                    return
                }
                ServiceState.INITIALIZING -> {
                    logger.warn(
                            "HazelService: Already initializing, skipping duplicate initialization attempt"
                    )
                    return
                }
                ServiceState.SHUTTING_DOWN -> {
                    logger.error("HazelService: Cannot initialize while shutting down")
                    throw IllegalStateException(
                            "Cannot initialize HazelService while it is shutting down"
                    )
                }
                ServiceState.STOPPED -> {
                    // Proceed with initialization
                }
            }

            state = ServiceState.INITIALIZING
            logger.info("HazelService: Initializing Hazelcast...")
            logger.info("HazelService: Cluster list = $hazelClusterList")
            logger.info("HazelService: Instance name = $hazelInstanceName")
            logger.info("HazelService: Group name = $hazelGroupName")
            logger.info(
                    "HazelService: Group password = ${hazelGroupPassword.take(3)}***"
            ) // Mask password for security
            logger.info("HazelService: Host name = $hazelHostName")
            logger.info("HazelService: Host port = $hazelHostPort")

            try {
                // Create Hazelcast configuration
                val config =
                        Config().apply {
                            instanceName = hazelInstanceName
                            clusterName = hazelGroupName

                            // Configure network settings
                            networkConfig =
                                    NetworkConfig().apply {
                                        // Use configured host and port
                                        publicAddress = hazelHostName
                                        port = hazelHostPort

                                        // Configure TCP/IP cluster discovery
                                        join.apply {
                                            multicastConfig.isEnabled = false
                                            tcpIpConfig =
                                                    TcpIpConfig().apply {
                                                        isEnabled = true
                                                        members =
                                                                hazelClusterList.split(",").map {
                                                                    it.trim()
                                                                }
                                                    }
                                        }
                                    }
                        }

                // Create Hazelcast instance
                val instance = Hazelcast.newHazelcastInstance(config)
                hazelcastInstance.set(instance)

                // Create Hazelcast client connected to local node
                val clientConfig =
                        ClientConfig().apply {
                            clusterName = hazelGroupName
                            networkConfig.addAddress("$hazelHostName:$hazelHostPort")
                        }
                val client = HazelcastClient.newHazelcastClient(clientConfig)
                hazelcastClient.set(client)

                state = ServiceState.RUNNING
                logger.info("HazelService: Hazelcast instance created successfully")
                logger.info("HazelService: Hazelcast client created successfully")
                logger.info("HazelService: Cluster members: ${instance.cluster?.members}")
            } catch (e: Exception) {
                state = ServiceState.STOPPED
                hazelcastInstance.set(null)
                logger.error("HazelService: Failed to create Hazelcast instance", e)
                throw e
            }
        }
    }

    /**
     * Shutdown the Hazelcast instance. This method is thread-safe and will only shutdown if the
     * service is running. This method should be called during application shutdown.
     */
    fun shutdown() {
        lock.withLock {
            when (state) {
                ServiceState.STOPPED -> {
                    logger.info("HazelService: Already stopped, skipping shutdown")
                    return
                }
                ServiceState.SHUTTING_DOWN -> {
                    logger.warn(
                            "HazelService: Already shutting down, skipping duplicate shutdown attempt"
                    )
                    return
                }
                ServiceState.INITIALIZING -> {
                    logger.warn("HazelService: Service is still initializing, forcing shutdown")
                    // Continue with shutdown
                }
                ServiceState.RUNNING -> {
                    // Proceed with shutdown
                }
            }

            state = ServiceState.SHUTTING_DOWN
            logger.info("HazelService: Shutting down Hazelcast...")

            try {
                // Shutdown client first
                hazelcastClient.get()?.let {
                    logger.info("HazelService: Shutting down Hazelcast client...")
                    it.shutdown()
                    logger.info("HazelService: Hazelcast client shutdown complete")
                }
                        ?: run { logger.warn("HazelService: No Hazelcast client to shutdown") }

                // Then shutdown instance
                hazelcastInstance.get()?.let {
                    logger.info("HazelService: Shutting down Hazelcast instance...")
                    it.shutdown()
                    logger.info("HazelService: Hazelcast instance shutdown complete")
                }
                        ?: run { logger.warn("HazelService: No Hazelcast instance to shutdown") }
            } finally {
                hazelcastClient.set(null)
                hazelcastInstance.set(null)
                state = ServiceState.STOPPED
                logger.info("HazelService: Service state set to STOPPED")
            }
        }
    }

    /**
     * Get the Hazelcast instance. This method uses AtomicReference for lock-free thread-safe reads.
     * @return The HazelcastInstance, or null if not initialized
     */
    fun getInstance(): HazelcastInstance? {
        return hazelcastInstance.get()
    }

    /**
     * Get the Hazelcast client instance. This method uses AtomicReference for lock-free thread-safe
     * reads.
     * @return The HazelcastInstance client, or null if not initialized
     */
    fun getClient(): HazelcastInstance? {
        return hazelcastClient.get()
    }

    /**
     * Get the current state of the service.
     * @return The current ServiceState
     */
    fun getState(): ServiceState {
        lock.withLock {
            return state
        }
    }

    /**
     * Check if the service is running.
     * @return true if the service is in RUNNING state, false otherwise
     */
    fun isRunning(): Boolean {
        lock.withLock {
            return state == ServiceState.RUNNING
        }
    }
}
