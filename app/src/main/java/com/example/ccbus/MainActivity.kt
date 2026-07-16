package com.example.ccbus

import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject
import java.net.URL
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var busId: EditText
    private lateinit var searchBtn: Button
    private lateinit var spinner: Spinner
    private lateinit var textView2: TextView
    private lateinit var recyclerViewStops: RecyclerView

    private var routeOptions: List<RouteOption> = emptyList()
    private var currentRoute: String = ""
    private var currentDirection: String = ""
    private var currentServiceType: String = "1"
    private var routeStopCache: List<JSONObject> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        busId = findViewById(R.id.BusId)
        searchBtn = findViewById(R.id.SearchBtn)
        spinner = findViewById(R.id.spinner)
        textView2 = findViewById(R.id.textView2)
        recyclerViewStops = findViewById(R.id.recyclerViewStops)

        recyclerViewStops.layoutManager = LinearLayoutManager(this)
        recyclerViewStops.adapter = BusStopAdapter(emptyList()) { }

        searchBtn.setOnClickListener {
            val route = busId.text.toString().trim().uppercase()

            if (route.isEmpty()) {
                textView2.text = "請先輸入巴士號碼"
                return@setOnClickListener
            }

            recyclerViewStops.adapter = BusStopAdapter(emptyList()) { }
            routeOptions = emptyList()
            currentRoute = ""
            currentDirection = ""
            currentServiceType = "1"

            loadRouteOptions(route)
        }

        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (routeOptions.isEmpty()) return

                val selected = routeOptions[position]

                if (selected.route == currentRoute &&
                    selected.bound == currentDirection &&
                    selected.serviceType == currentServiceType
                ) {
                    return
                }

                currentRoute = selected.route
                currentDirection = selected.bound
                currentServiceType = selected.serviceType

                textView2.text = "已切換方向: ${selected.displayText}"
                loadBusStops(selected.route, selected.bound, selected.serviceType)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
            }
        }
    }

    private fun loadRouteOptions(route: String) {
        textView2.text = "搜尋路線中: $route"

        Thread {
            try {
                val apiUrl = "https://data.etabus.gov.hk/v1/transport/kmb/route/"
                val jsonText = URL(apiUrl).readText()
                val jsonObject = JSONObject(jsonText)
                val dataArray = jsonObject.getJSONArray("data")

                val result = mutableListOf<RouteOption>()

                for (i in 0 until dataArray.length()) {
                    val item = dataArray.getJSONObject(i)
                    val apiRoute = item.optString("route")

                    if (apiRoute.equals(route, ignoreCase = true)) {
                        val bound = item.optString("bound")
                        val serviceType = item.optString("service_type", "1")
                        val origTc = item.optString("orig_tc")
                        val destTc = item.optString("dest_tc")

                        val displayText = if (origTc.isNotEmpty() && destTc.isNotEmpty()) {
                            "$route - $origTc → $destTc"
                        } else {
                            "$route - bound=$bound, serviceType=$serviceType"
                        }

                        result.add(
                            RouteOption(
                                route = apiRoute,
                                bound = bound,
                                serviceType = serviceType,
                                displayText = displayText
                            )
                        )
                    }
                }

                runOnUiThread {
                    if (result.isEmpty()) {
                        routeOptions = emptyList()
                        spinner.adapter = null
                        recyclerViewStops.adapter = BusStopAdapter(emptyList()) { }
                        textView2.text = "找不到路線: $route"
                    } else {
                        routeOptions = result

                        val displayList = routeOptions.map { it.displayText }
                        val spinnerAdapter = ArrayAdapter(
                            this,
                            android.R.layout.simple_spinner_item,
                            displayList
                        )
                        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
                        spinner.adapter = spinnerAdapter

                        val first = routeOptions[0]
                        currentRoute = first.route
                        currentDirection = first.bound
                        currentServiceType = first.serviceType

                        textView2.text = "已自動選擇: ${first.displayText}"
                        loadBusStops(first.route, first.bound, first.serviceType)
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    textView2.text = "搜尋路線失敗: ${e.message}"
                }
            }
        }.start()
    }

    private fun loadBusStops(route: String, direction: String, serviceType: String) {
        textView2.text = "載入中: route=$route, direction=$direction, serviceType=$serviceType"

        Thread {
            try {
                if (routeStopCache.isEmpty()) {
                    val apiUrl = "https://data.etabus.gov.hk/v1/transport/kmb/route-stop"
                    val jsonText = URL(apiUrl).readText()
                    val jsonObject = JSONObject(jsonText)
                    val dataArray = jsonObject.getJSONArray("data")

                    val tempList = mutableListOf<JSONObject>()
                    for (i in 0 until dataArray.length()) {
                        tempList.add(dataArray.getJSONObject(i))
                    }
                    routeStopCache = tempList
                }

                val stopList = mutableListOf<BusStopItem>()

                for (item in routeStopCache) {
                    val apiRoute = item.optString("route")
                    val apiBound = item.optString("bound")
                    val apiServiceType = item.optString("service_type")

                    if (apiRoute.equals(route, ignoreCase = true) &&
                        apiBound == direction &&
                        apiServiceType == serviceType
                    ) {
                        val stopId = item.getString("stop")
                        val seq = item.getInt("seq")
                        val stopName = getStopName(stopId)

                        stopList.add(
                            BusStopItem(
                                stopId = stopId,
                                stopName = stopName,
                                seq = seq
                            )
                        )
                    }
                }

                stopList.sortBy { it.seq }

                runOnUiThread {
                    if (stopList.isEmpty()) {
                        textView2.text = "找不到站點資料: $route / $direction / $serviceType"
                        recyclerViewStops.adapter = BusStopAdapter(emptyList()) { }
                    } else {
                        textView2.text = "已載入 ${stopList.size} 個站點"
                        recyclerViewStops.adapter = BusStopAdapter(stopList) { stopItem ->
                            loadEta(stopItem)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    textView2.text = "載入站點失敗: ${e.message}"
                    recyclerViewStops.adapter = BusStopAdapter(emptyList()) { }
                }
            }
        }.start()
    }

    private fun getStopName(stopId: String): String {
        return try {
            val stopUrl = "https://data.etabus.gov.hk/v1/transport/kmb/stop/$stopId"
            val stopJsonText = URL(stopUrl).readText()
            val stopJsonObject = JSONObject(stopJsonText)
            val dataObject = stopJsonObject.getJSONObject("data")
            dataObject.getString("name_tc")
        } catch (e: Exception) {
            "未知站名"
        }
    }

    private fun formatEtaTime(eta: String): String {
        return try {
            val odt = OffsetDateTime.parse(eta)
            val formatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault())
            odt.format(formatter)
        } catch (e: Exception) {
            eta
        }
    }

    private fun getEtaMinutesText(eta: String): String {
        return try {
            val etaTime = OffsetDateTime.parse(eta)
            val now = OffsetDateTime.now()
            val minutes = ChronoUnit.MINUTES.between(now, etaTime)

            when {
                minutes < 0 -> "已開出"
                minutes == 0L -> "即將到站"
                else -> "仲有 ${minutes} 分鐘"
            }
        } catch (e: Exception) {
            "時間未知"
        }
    }

    private fun loadEta(stopItem: BusStopItem) {
        Thread {
            try {
                val etaUrl = "https://data.etabus.gov.hk/v1/transport/kmb/eta/${stopItem.stopId}/${currentRoute}/${currentServiceType}"
                val jsonText = URL(etaUrl).readText()
                val jsonObject = JSONObject(jsonText)
                val dataArray = jsonObject.getJSONArray("data")

                var etaText = "未有到站時間"

                for (i in 0 until dataArray.length()) {
                    val item = dataArray.getJSONObject(i)

                    val route = item.optString("route")
                    val eta = item.optString("eta")
                    val remark = item.optString("rmk_tc")

                    if (route.equals(currentRoute, ignoreCase = true) &&
                        eta.isNotEmpty() &&
                        eta != "null"
                    ) {
                        val formattedEta = formatEtaTime(eta)
                        val etaMinutesText = getEtaMinutesText(eta)

                        etaText = "站點: ${stopItem.stopName}\n下一班: $etaMinutesText\n時間: $formattedEta"

                        if (remark.isNotEmpty() && remark != "null") {
                            etaText += "\n備註: $remark"
                        }
                        break
                    }
                }

                runOnUiThread {
                    textView2.text = etaText
                }
            } catch (e: Exception) {
                runOnUiThread {
                    textView2.text = "讀取 ETA 失敗: ${e.message}"
                }
            }
        }.start()
    }
}