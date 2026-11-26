package com.example.Zhuki

import org.simpleframework.xml.ElementList
import org.simpleframework.xml.Root
import retrofit2.Retrofit
import retrofit2.converter.simplexml.SimpleXmlConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query

@Root(name = "ValCurs", strict = false)
data class CbrResponse(
    @field:ElementList(name = "Record", inline = true, required = false)
    var records: List<CbrRecord>? = null
)

@Root(name = "Record", strict = false)
data class CbrRecord(
    @field:org.simpleframework.xml.Attribute(name = "Code", required = false)
    var code: String? = null,
    @field:org.simpleframework.xml.Attribute(name = "Buy", required = false)
    var buy: String? = null
)

interface CbrApi {
    @Headers("User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
    @GET("scripts/xml_metall.asp")
    suspend fun getGoldPrice(
        @Query("date_req1") date1: String,
        @Query("date_req2") date2: String
    ): CbrResponse

    companion object {
        private const val BASE_URL = "https://www.cbr.ru/"
        fun create(): CbrApi {
            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .addConverterFactory(SimpleXmlConverterFactory.create())
                .build()
                .create(CbrApi::class.java)
        }
    }
}