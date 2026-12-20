package com.example.wmswherther.data.db.Repositories

import android.util.Log
import com.example.wmsRemote.data.enums.OperationType
import com.example.wmswherther.data.db.Entityes.Barcode
import com.example.wmswherther.data.db.Entityes.Catalog
import com.example.wmswherther.data.db.Entityes.Cell
import com.example.wmswherther.data.db.Entityes.Change
import com.example.wmswherther.data.db.Entityes.Goods
import com.example.wmswherther.data.db.Entityes.IncomeItem
import com.example.wmswherther.data.db.Entityes.InventoryDiffItem
import com.example.wmswherther.data.db.Entityes.Movement
import com.example.wmswherther.data.db.Entityes.OutcomeItem
import com.example.wmswherther.data.db.Entityes.SessionIncome
import com.example.wmswherther.data.db.Entityes.SessionInventory
import com.example.wmswherther.data.db.Entityes.SessionOutcome
import com.example.wmswherther.data.db.Entityes.SessionPicker
import com.example.wmswherther.data.db.PullItem
import com.example.wmswherther.data.db.Request
import com.example.wmswherther.data.enums.Entities
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray

class SyncRepository (
    private val request: Request,
    private val client: OkHttpClient
) {

    suspend fun syncPush(
        ip: String,
        operation: Change
    ) {

       when(operation.operationType) {

            OperationType.InsertBarcode.ordinal -> {

                val barcode = Gson().fromJson(
                    operation.payload,
                    Barcode::class.java
                )

                request.sendBarcode(ip, barcode, client)
            }
            OperationType.InsertMovement.ordinal -> {

                val movement = Gson().fromJson(
                    operation.payload,
                    Movement::class.java
                )

                request.sendMovement(ip, movement, client)
            }
            OperationType.InsertCatalog.ordinal -> {

                val catalog = Gson().fromJson(
                    operation.payload,
                    Catalog::class.java
                )

                request.sendCatalog(ip, catalog, client)
            }
            OperationType.InsertCell.ordinal -> {

                val cell = Gson().fromJson(
                    operation.payload,
                    Cell::class.java
                )

                request.sendCell(ip, cell, client)
            }
            OperationType.InsertGoods.ordinal -> {

                val goods = Gson().fromJson(
                    operation.payload,
                    Goods::class.java
                )

                request.sendGoods(ip, goods, client)
            }
            OperationType.InsertInventoryDiff.ordinal -> {

                val inventoryDiff = Gson().fromJson(
                    operation.payload,
                    InventoryDiffItem::class.java
                )

                request.sendInventoryDiffItem(ip, inventoryDiff, client)
            }
            OperationType.InsertInventorySession.ordinal -> {

                val inventorySession = Gson().fromJson(
                    operation.payload,
                    SessionInventory::class.java
                )

                request.sendInventorySession(ip, inventorySession, client)
            }
            OperationType.InsertIncomeSession.ordinal -> {

               val incomeSession = Gson().fromJson(
                   operation.payload,
                   SessionIncome::class.java
               )

               request.sendIncomeSession(ip, incomeSession, client)
           }
            OperationType.InsertIncomeItem.ordinal -> {

               val incomeItem = Gson().fromJson(
                   operation.payload,
                   IncomeItem::class.java
               )

               request.sendIncomeItem(ip, incomeItem, client)
           }
            OperationType.UpdateCell.ordinal -> {

                val cell = Gson().fromJson(
                    operation.payload,
                    Cell::class.java
                )

                request.updateCell(ip, cell, client)
            }
            OperationType.UpdateGoods.ordinal -> {
               request.updateGoods(ip, operation.payload, client)
           }
            OperationType.UpdateIncomeSession.ordinal ->{
                val sessionIncome = Gson().fromJson(
                    operation.payload,
                    SessionIncome::class.java
                )

                request.updateIncomeSession(ip, sessionIncome, client)

                //update change
            }
            OperationType.UpdateInventorySession.ordinal ->{
                val sessionInventory = Gson().fromJson(
                    operation.payload,
                    SessionInventory::class.java
                )

                request.updateInventorySession(ip, sessionInventory, client)
            }
            OperationType.UpdatePickerSession.ordinal ->{
                val pickerSession = Gson().fromJson(
                    operation.payload,
                    SessionPicker::class.java
                )

                request.updateAssemblySession(ip, pickerSession, client)
            }
            OperationType.DeleteIncomeSession.ordinal ->{
               val incomeSession = Gson().fromJson(
                   operation.payload,
                   SessionIncome::class.java
               )

               request.deleteIncomeSession(ip, incomeSession, client)
           }
            OperationType.DeleteGoods.ordinal ->{
               val goods = Gson().fromJson(
                   operation.payload,
                   Goods::class.java
               )

               request.deleteGoods(ip, goods, client)
           }
            OperationType.InsertOutcomeSession.ordinal -> {
               val entity = Gson().fromJson(operation.payload, SessionOutcome::class.java)
               request.sendOutcomeSession(ip, entity, client)
           }
            OperationType.InsertOutcomeItem.ordinal -> {
               val entity = Gson().fromJson(operation.payload, OutcomeItem::class.java)
               request.sendOutcomeItem(ip, entity, client)
           }
            OperationType.UpdateOutcomeSession.ordinal -> {
               val entity = Gson().fromJson(operation.payload, SessionOutcome::class.java)
               request.updateOutcomeSession(ip, entity, client)
           }
            OperationType.UpdateOutcomeItem.ordinal -> {
               val entity = Gson().fromJson(operation.payload, OutcomeItem::class.java)
               request.updateOutcomeItem(ip, entity, client)
           }


        }
    }
    suspend fun syncPull(
        ip: String,
        operation: List<PullItem>
    ): List<Pair<Entities, JSONArray>> = supervisorScope { // Используем supervisorScope для независимости запросов

        val deferredResults = operation.map { dataType ->
            async {
                try {
                    val jsonArray: JSONArray = when (dataType.entity) {
                        Entities.Catalog -> request.getCatalogs(ip, client, dataType.time)
                        Entities.Goods -> request.getGoods(ip, client, dataType.time)
                        Entities.Barcode -> request.getBarcodes(ip, client, dataType.time)
                        Entities.Cell -> request.getCells(ip, client, dataType.time)
                        Entities.TypeCell -> request.getCellTypes(ip, client, dataType.time)
                        Entities.Credential -> request.getCredentials(ip, client, dataType.time)
                        Entities.IncomeItem -> request.getIncomeItem(ip, client, dataType.time)
                        Entities.InventoryDiffItem -> request.getInventoryDiffItem(ip, client, dataType.time)
                        Entities.Movement -> request.getMovement(ip, client, dataType.time)
                        Entities.OutcomeItem -> request.getOutcomeItem(ip, client, dataType.time)
                        Entities.Package -> request.getPackageEntity(ip, client, dataType.time)
                        Entities.PickerItem -> request.getPickerItems(ip, client, dataType.time)
                        Entities.Service -> request.getService(ip, client, dataType.time)
                        Entities.SessionIncome -> request.getSessionIncome(ip, client, dataType.time)
                        Entities.SessionInventory -> request.getSessionInventory(ip, client, dataType.time)
                        Entities.SessionOutcome -> request.getSessionOutcome(ip, client, dataType.time)
                        Entities.SessionPicker -> request.getSessionPicker(ip, client, dataType.time)
                        Entities.Supplier -> request.getSuppliers(ip, client, dataType.time)
                        Entities.TrueSign -> request.getTrueSign(ip, client, dataType.time)
                        Entities.User -> request.getUsers(ip, client, dataType.time)
                        Entities.Batches -> request.getBatches(ip, client, dataType.time)
                    }
                    // Возвращаем успешную пару
                    Pair(dataType.entity, jsonArray)
                } catch (e: Exception) {
                    Log.e(
                        "#####",
                        "Ошибка при загрузке данных для ${dataType.entity}: ${e.localizedMessage}",
                        e
                    )
                    // Возвращаем null в случае ошибки, чтобы потом отфильтровать
                    null
                }
            }
        }

        val result = deferredResults.awaitAll().filterNotNull()

        // 3. Возвращаем собранный список
        return@supervisorScope result
    }
}