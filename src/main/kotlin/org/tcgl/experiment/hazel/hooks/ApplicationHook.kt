package org.tcgl.experiment.hazel.hooks

import io.quarkus.runtime.ShutdownEvent
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import jakarta.inject.Inject
import org.jboss.logging.Logger
import org.tcgl.experiment.hazel.service.HazelService

@ApplicationScoped
class ApplicationHook {

    private val logger = Logger.getLogger(ApplicationHook::class.java)

    @Inject lateinit var hazelService: HazelService

    fun onStart(@Observes event: StartupEvent) {
        logger.info("HazelHooks: Application is starting...")
        hazelService.initialize()
    }

    fun onStop(@Observes event: ShutdownEvent) {
        logger.info("HazelHooks: Application is stopping...")
        hazelService.shutdown()
    }
}
