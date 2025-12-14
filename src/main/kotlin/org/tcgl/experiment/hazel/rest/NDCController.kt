package org.tcgl.experiment.hazel.rest

import io.smallrye.mutiny.subscription.DemandPacer
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.PUT
import jakarta.ws.rs.Path
import jakarta.ws.rs.Produces
import jakarta.ws.rs.core.MediaType
import org.tcgl.experiment.hazel.service.GsonService.Companion.rootGson
import org.tcgl.experiment.hazel.service.HazelService

@Path("/ndc")
class NDCController {
    @Inject
    lateinit var hazelService: HazelService

    @GET
    // The path here is relative to the class @Path("/ndc/earmark").
    // The curly braces {} denote a variable path parameter.
    @Path("earmark/{accountNumber}")
    @Produces(MediaType.APPLICATION_JSON)
    fun earmarkFetch(accountNumber: String): NDCResponse {
        // response with error if the hazelcastInstance has not been initialized
        val hazelcastInstance = hazelService.getInstance() ?: run { return NDCResponseError() }
        val ndcPositon = hazelcastInstance.getMap<String, Int>("ndcPosition")
        val currentPosition = ndcPositon.get(accountNumber) ?: return NDCResponseError()

        return NDCResponse(
            currentPosition
        )
    }

    @PUT
    // The path here is relative to the class @Path("/ndc/earmark").
    // The curly braces {} denote a variable path parameter.
    @Path("earmark")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    fun earmarkSetup(requestBody: String): NDCResponse {
        val request = rootGson.fromJson(requestBody, NDCRequest::class.java)

        // response with error if the hazelcastInstance has not been initialized
        val hazelcastInstance = hazelService.getInstance() ?: run { return NDCResponseError() }
        val ndcPositon = hazelcastInstance.getMap<String, Int>("ndcPosition")

        ndcPositon.lock(request.accountNumber).run {
            try {
                val accountPosition = ndcPositon.get(request.accountNumber)
                if (accountPosition != null) {
                    return NDCResponseError()
                }
                ndcPositon.set(request.accountNumber, request.amountInCents)
            } finally {
                ndcPositon.unlock(request.accountNumber)
            }
        }

        return NDCResponse(
            request.amountInCents
        )
    }

    @POST
    @Path("earmark")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    fun earmarkRequest(requestBody: String): NDCResponse {
        val request = rootGson.fromJson(requestBody, NDCRequest::class.java)

        // response with error if the hazelcastInstance has not been initialized
        val hazelcastInstance = hazelService.getInstance() ?: run { return NDCResponseError() }
        val ndcPositon = hazelcastInstance.getMap<String, Int>("ndcPosition")

        var newPosition: Int = 0
        // lock the account key and then add
        ndcPositon.lock(request.accountNumber).run {
            try {
                val currentPosition = ndcPositon.get(request.accountNumber) ?: return NDCResponseError()

                // calculate the new position
                newPosition = currentPosition + request.amountInCents

                // check that the position is positive
                if (newPosition <= 0) {
                    return NDCResponseError()
                }

                ndcPositon.set(request.accountNumber, newPosition)
            } finally {
                ndcPositon.unlock(request.accountNumber)
            }
        }

        return NDCResponse(
            newPosition
        )
    }

    companion object {
        fun NDCResponseError() = NDCResponse(
            -1
        )
    }
}

data class NDCResponse(
    val updatedPosition: Int
)

data class NDCRequest(
    val accountNumber: String,
    val operation: Int? = null,
    val amountInCents: Int,
)
