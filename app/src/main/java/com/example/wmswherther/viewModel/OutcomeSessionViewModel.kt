package com.example.wmswherther.viewModel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.wmsRemote.data.db.Dao
import com.example.wmsRemote.data.enums.OperationType
import com.example.wmsRemote.data.enums.StatusType
import com.example.wmswherther.Classes.IncomeItem
import com.example.wmswherther.data.db.Entityes.Cell
import com.example.wmswherther.data.factory.ChangeFactory
import com.example.wmswherther.data.factory.IncomeItemFactory
import com.example.wmswherther.data.factory.MovementFactory
import com.google.gson.Gson

class OutcomeSessionViewModel : ViewModel() {
    private val _items = MutableLiveData<List<IncomeItem>>(emptyList())
    private val _currentCellName = MutableLiveData<String>()
    private val _currentCountOfCount = MutableLiveData<Int>(0)
    private val _countOfCount = MutableLiveData<Int>(0)
    private val _isFinish = MutableLiveData<Boolean>(false)
    private val _selectedItem = MutableLiveData<Int>(0)

    val items: LiveData<List<IncomeItem>> get() = _items
    val currentCellName: LiveData<String> get() = _currentCellName
    val CurrentCountOfCount: LiveData<Int> get() = _currentCountOfCount
    val CountOfCount: LiveData<Int> get() = _countOfCount
    val IsFinish: LiveData<Boolean> get() = _isFinish
    val stack: ArrayDeque<List<IncomeItem>> = ArrayDeque()
    val cellStack: ArrayDeque<String> = ArrayDeque()

    fun setSelectedItem(selectedItemCount: Int) {
        _selectedItem.value = selectedItemCount
    }

    fun getSelectedItem(): Int = _selectedItem.value ?: 0
    fun setCellName(name: String) {
        _currentCellName.value = name
        if (cellStack.isEmpty() && name.isNotEmpty()) {
            cellStack.addLast(name)
        }
    }

    fun updateItems(newItems: List<IncomeItem>) {
        val teCollection = mutableListOf<IncomeItem>()
        val otherCollection = mutableListOf<IncomeItem>()
        var total = 0
        var current = 0

        newItems.forEach { item ->
            if (item.isExpandable) {
                teCollection.add(item)
            } else if (!item.isShown) {
                teCollection.add(item)
                total += item.allCount
                current += item.haveCount
            } else {
                otherCollection.add(item)
                total += item.allCount
                current += item.haveCount
            }
        }

        _items.value = teCollection + otherCollection
        _countOfCount.value = total
        _currentCountOfCount.value = current
        _isFinish.value = total > 0 && current == total
    }

    fun setSelection(checked: Boolean) {
        val updated = _items.value.orEmpty().map { item ->
            when (item) {
                is IncomeItem.TEItem -> item.apply { haveCount = if (checked) 1 else 0 }
                is IncomeItem.GoodsItem -> item.apply { haveCount = if (checked) allCount else 0 }
                else -> item
            }
        }
        updateItems(updated)
    }

    suspend fun loadItems(dao: Dao, sessionId: String, outCell: Cell): List<IncomeItem> {
        val outcomeItems = dao.getAllOutcomeItemBySessionId(sessionId)
            .filter { it.status == StatusType.Created.ordinal && !it.isDeleted }
        val teTypes = dao.getCellTypes().filter { it.type.equals("te", ignoreCase = true) }.map { it.id }.toSet()

        val result = mutableListOf<IncomeItem>()
        val addedTeIds = mutableSetOf<String>()

        for (outItem in outcomeItems) {
            val goods = dao.getGoodsById(outItem.goodsId) ?: continue
            val catalog = dao.getCatalogById(goods.catalogId) ?: continue
            val cell = dao.getCellById(goods.cellId)
            val isTeCell = cell.typeCellId in teTypes

            if (isTeCell) {
                if (addedTeIds.add(cell.id)) {
                    result += IncomeItemFactory.createVisibleTE(
                        name = cell.name,
                        id = cell.id,
                        parentCellId = outCell.id,
                        parentCellName = outCell.name,
                        typeCellId = cell.typeCellId
                    )
                }
                result += IncomeItemFactory.createInvisibleGoods(
                    name = catalog.name,
                    id = goods.id,
                    catalogId = catalog.id,
                    parentCellId = cell.id,
                    parentCellName = cell.name,
                    supplierId = catalog.supplierId,
                    allCount = goods.amount,
                    other = goods.other
                )
            } else {
                result += IncomeItemFactory.createVisibleGoods(
                    name = catalog.name,
                    id = goods.id,
                    catalogId = catalog.id,
                    parentCellId = outCell.id,
                    parentCellName = outCell.name,
                    supplierId = catalog.supplierId,
                    allCount = goods.amount,
                    other = goods.other
                )
            }
        }
        return result
    }

    suspend fun finishSession(dao: Dao, sessionId: String) {
        val session = dao.getOutcomeSessionById(sessionId) ?: return
        val outcomeSystemCell = dao.getCellByName("outcome")
        val outcomeItems = dao.getAllOutcomeItemBySessionId(sessionId)
            .filter { it.status == StatusType.Created.ordinal && !it.isDeleted }
        val now = System.currentTimeMillis()
        val processedTeIds = mutableSetOf<String>()

        for (outItem in outcomeItems) {
            val goods = dao.getGoodsById(outItem.goodsId)
            if (goods != null) {
                // 1. Создаем движение в системную ячейку outcome
                val movement = MovementFactory.create(
                    cellFromId = goods.cellId,
                    cellToId = outcomeSystemCell.id,
                    catalogId = goods.catalogId,
                    goodsId = goods.id,
                    qty = goods.amount.toString(),
                    operationType = OperationType.Movement,
                    entityId = session.id
                )
                val moveChange = ChangeFactory.create(
                    entityId = movement.id,
                    supplierId = session.supplierId,
                    operationType = OperationType.InsertMovement,
                    payload = Gson().toJson(movement),
                    payloadBefore = Gson().toJson(movement)
                )
                dao.insertMovementSync(movement, moveChange)

                // 2. Удаляем отгруженный товар с остатков
                val deletedGoods = goods.copy(updatedAt = now, deletedAt = now, isDeleted = true)
                val delChange = ChangeFactory.create(
                    entityId = goods.id,
                    supplierId = session.supplierId,
                    operationType = OperationType.DeleteGoods,
                    payload = Gson().toJson(deletedGoods),
                    payloadBefore = Gson().toJson(goods)
                )
                dao.deleteGoodsAsync(deletedGoods, delChange)
                processedTeIds.add(goods.cellId)
            }

            // 3. Закрываем строку отгрузки
            val updatedOutItem = outItem.copy(status = StatusType.Finished.ordinal, updatedAt = now)
            val itemChange = ChangeFactory.create(
                entityId = outItem.id,
                supplierId = session.supplierId,
                operationType = OperationType.UpdateOutcomeItem,
                payload = Gson().toJson(updatedOutItem),
                payloadBefore = Gson().toJson(outItem)
            )
            dao.updateOutcomeItem(updatedOutItem)
            dao.insertOutcomeChanges(itemChange)
        }

        // 4. Освобождаем пустые ТЕ от привязки к воротам отгрузки
        val teTypes = dao.getCellTypes().filter { it.type.equals("te", ignoreCase = true) }.map { it.id }.toSet()
        for (cellId in processedTeIds) {
            val cell = dao.getCellById(cellId)
            if (cell.typeCellId in teTypes && dao.getGoodsByCellId(cellId).isEmpty()) {
                val freedCell = cell.copy(parentCellId = null, updatedAt = now)
                val cellChange = ChangeFactory.create(
                    entityId = cell.id,
                    supplierId = session.supplierId,
                    operationType = OperationType.UpdateCell,
                    payload = Gson().toJson(freedCell),
                    payloadBefore = Gson().toJson(cell)
                )
                dao.updateCellAsync(freedCell, cellChange)
            }
        }

        // 5. Закрываем шапку сессии отгрузки
        val finishedSession = session.copy(
            status = StatusType.Finished.ordinal,
            finishedAt = now,
            updatedAt = now
        )
        val sessionChange = ChangeFactory.create(
            entityId = session.id,
            supplierId = session.supplierId,
            operationType = OperationType.UpdateOutcomeSession,
            payload = Gson().toJson(finishedSession),
            payloadBefore = Gson().toJson(session)
        )
        dao.updateOutcomeSession(finishedSession)
        dao.insertOutcomeSessionChanges(sessionChange)
    }
}
