package com.example.assettracker.network
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.POST
interface ApiService {
    @POST("api/v1/locations/batch") suspend fun postBatchLocations(@Body batch:LocationBatchRequest):Response<SyncResponse>
    @POST("api/v1/device/status") suspend fun postDeviceStatus(@Body status:DeviceStatusEventDto):Response<SyncResponse>
}
