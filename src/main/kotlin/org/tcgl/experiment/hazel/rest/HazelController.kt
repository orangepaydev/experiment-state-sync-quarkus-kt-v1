package org.tcgl.experiment.hazel.rest

import jakarta.inject.Inject
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import org.tcgl.experiment.hazel.service.HazelService

/** Example REST endpoint demonstrating how to inject and use HazelService. */
@Path("/hazel")
class HazelController {

    @Inject lateinit var hazelService: HazelService

    @GET
    @Path("/status")
    @Produces(MediaType.APPLICATION_JSON)
    fun getStatus(): Map<String, Any?> {
        val instance = hazelService.getInstance()
        return mapOf(
                "serviceState" to hazelService.getState().name,
                "isRunning" to hazelService.isRunning(),
                "hazelcastInitialized" to (instance != null),
                "instanceName" to instance?.name,
                "clusterSize" to instance?.cluster?.members?.size,
                "clusterMembers" to instance?.cluster?.members?.map { it.address.toString() }
        )
    }
}
