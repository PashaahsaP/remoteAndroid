
package com.example.wmsRemote.viewModel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.wmsRemote.data.enums.OperationType
import com.example.wmsRemote.data.enums.StatusType
import com.example.wmswherther.Classes.AssemblyItem
import com.example.wmswherther.data.db.Entityes.Cell
import com.example.wmswherther.data.db.Entityes.Change
import com.example.wmswherther.data.db.Entityes.Movement
import com.example.wmswherther.data.db.Entityes.OutcomeItem
import com.example.wmswherther.data.db.Entityes.PickerItem
import com.example.wmswherther.data.db.Entityes.SessionOutcome
import com.example.wmswherther.data.db.Entityes.SessionPicker
import com.example.wmswherther.data.db.Repositories.AssemblyRepository
import com.example.wmswherther.data.factory.CellFactory
import com.example.wmswherther.data.factory.ChangeFactory
import com.example.wmswherther.data.factory.MovementFactory
import com.example.wmswherther.viewModel.MainViewModel
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.junit.internal.Classes
import java.util.UUID

class AssemblySessionViewModel : ViewModel() {
    private val _count = MutableLiveData<Int>()
    val menuStatus: LiveData<Int> get() = _menuStatus
    val assemblyStatus: LiveData<Int> get() = _assemblyStatus
    val activeElement: LiveData<AssemblyItem> get() = _activeElement
    val items: LiveData<List<AssemblyItem>> get() = _items
    val resultCollection:LiveData<List<AssemblyItem>> get() = _resultCollection
    val count: LiveData<Int>get() = _count


    var _menuStatus = MutableLiveData<Int> ()
    var _assemblyStatus = MutableLiveData<Int> ()
    var _activeElement = MutableLiveData<AssemblyItem>()
    var _items = MutableLiveData<List<AssemblyItem>>()
    var _resultCollection = MutableLiveData<List<AssemblyItem>>(listOf())
    fun appendResultItem(item : AssemblyItem){
        _resultCollection.value = _resultCollection.value?.plus(item)
    }

    fun loadCollection(assemblyRepo: AssemblyRepository,
                       sessionId: String)
    {
        viewModelScope.launch {
            var data : MutableList<AssemblyItem> = mutableListOf()
            withContext(Dispatchers.IO) {
                data = getPickerItemsAndMappingToAssemblyItems(assemblyRepo, sessionId)
            }
            withContext(Dispatchers.Main){
                _items.value = data
                if (data.isNotEmpty()) {
                    _activeElement.value = data.first()
                }
            }
        }
    }


    fun finishSession(
        assemblyRepo: AssemblyRepository,
        outGate: String,
        sesssionId: String,
        viewModel: MainViewModel
    ) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                if (isOutCellType(assemblyRepo, outGate)) {
                    val session = assemblyRepo.getPickerSessionById(sesssionId)
                    val outCell = getOutCell(assemblyRepo, outGate, session)
                    val items = assemblyRepo.getPickerItems().filter { it.sessionId == session.id }

                    moveItemsToOutGate(items, assemblyRepo, outCell, session)
                    createOutcomeSessionAndItems(assemblyRepo, outCell, session)
                    changeSessionStatus(session, StatusType.Finished, assemblyRepo, outCell)
                }
            }
            withContext(Dispatchers.Main) {
                viewModel.exitFromSession()
            }
        }
    }

    private suspend fun moveItemsToOutGate(
        items: List<PickerItem>,
        assemblyRepo: AssemblyRepository,
        outCell: Cell,
        session: SessionPicker
    ) {
        val results = _resultCollection.value.orEmpty()

        for (item in items) {
            val resultItem = results.firstOrNull { it.goodsId == item.goodsId }
            val dbGoods = assemblyRepo.getGoodsById(item.goodsId) ?: continue

            when {
                resultItem == null -> {
                    prepareNotExistingItem(item, assemblyRepo, session)
                }
                resultItem.amount == dbGoods.amount -> {
                    prepareOkItem(resultItem, assemblyRepo, outCell, session)
                }
                else -> {
                    prepareDiffCountItem(item, resultItem, assemblyRepo, outCell, session)
                }
            }
        }
    }
    private suspend fun createOutcomeSessionAndItems(
        assemblyRepo: AssemblyRepository,
        outCell: Cell,
        pickerSession: SessionPicker
    ) {
        val now = System.currentTimeMillis()
        val collectedItems = _resultCollection.value.orEmpty().filter { it.amount > 0 }
        if (collectedItems.isEmpty()) return

        val outcomeSession = SessionOutcome(
            id = UUID.randomUUID().toString(),
            supplierId = pickerSession.supplierId,
            toCellId = null,
            outCellId = outCell.id,
            status = StatusType.Created.ordinal,
            createdAt = now,
            startedAt = null,
            finishedAt = null,
            pickerSessionId = pickerSession.id,
            updatedAt = now,
            deletedAt = null,
            isDeleted = false,
            other = null
        )

        val sessionChange = ChangeFactory.create(
            entityId = outcomeSession.id,
            supplierId = pickerSession.supplierId,
            operationType = OperationType.InsertOutcomeSession,
            payload = Gson().toJson(outcomeSession),
            payloadBefore = Gson().toJson(outcomeSession)
        )
        assemblyRepo.insertOutcomeSessionSync(outcomeSession, sessionChange)

        for (item in collectedItems) {
            val outcomeItem = OutcomeItem(
                id = UUID.randomUUID().toString(),
                sessionId = outcomeSession.id,
                goodsId = item.goodsId,
                cellId = outCell.id,
                status = StatusType.Created.ordinal,
                createdAt = now,
                updatedAt = now,
                deletedAt = null,
                isDeleted = false,
                other = null
            )
            val itemChange = ChangeFactory.create(
                entityId = outcomeItem.id,
                supplierId = pickerSession.supplierId,
                operationType = OperationType.InsertOutcomeItem,
                payload = Gson().toJson(outcomeItem),
                payloadBefore = Gson().toJson(outcomeItem)
            )
            assemblyRepo.insertOutcomeItemSync(outcomeItem, itemChange)
        }
    }
    suspend fun prepareDiffCountItem(
        dbItem: PickerItem,
        resultItem: AssemblyItem,
        assemblyRepo: AssemblyRepository,
        outCell: Cell,
        session: SessionPicker
    ) {
        val cellFrom = assemblyRepo.getCellById(dbItem.cellId.toString())
        val cellLess = assemblyRepo.getCellByName("less")
        val cellMore = assemblyRepo.getCellByName("more")
        val goods = assemblyRepo.getGoodsById(dbItem.goodsId) ?: return
        val catalogId = assemblyRepo.getCatalogById(goods.catalogId).id

        if (resultItem.amount < goods.amount) {
            val movement = MovementFactory.create(
                cellFromId = cellFrom.id,
                cellToId = outCell.id,
                catalogId = catalogId,
                goodsId = goods.id,
                qty = resultItem.amount.toString(),
                operationType = OperationType.AssemblyMovement,
                entityId = session.id
            )
            val change = ChangeFactory.create(
                entityId = movement.id,
                supplierId = session.supplierId,
                operationType = OperationType.InsertMovement,
                payload = Gson().toJson(movement),
                payloadBefore = Gson().toJson(movement)
            )
            assemblyRepo.insertMovementSync(movement, change)

            val updatedGoods = goods.copy(cellId = outCell.id, amount = resultItem.amount)
            val goodsChange = ChangeFactory.create(
                entityId = goods.id,
                supplierId = session.supplierId,
                operationType = OperationType.UpdateGoods,
                payload = Gson().toJson(updatedGoods),
                payloadBefore = Gson().toJson(goods)
            )
            assemblyRepo.updateGoodsAsync(updatedGoods, goodsChange)

            val moreMovement = MovementFactory.create(
                cellFromId = cellFrom.id,
                cellToId = cellMore.id,
                catalogId = catalogId,
                goodsId = goods.id,
                qty = (resultItem.amount - goods.amount).toString(),
                operationType = OperationType.AssemblyMovement,
                entityId = session.id
            )
            val moreChange = ChangeFactory.create(
                entityId = moreMovement.id,
                supplierId = session.supplierId,
                operationType = OperationType.InsertMovement,
                payload = Gson().toJson(moreMovement),
                payloadBefore = Gson().toJson(moreMovement)
            )
            assemblyRepo.insertMovementSync(moreMovement, moreChange)
        }
    }

    suspend fun prepareNotExistingItem(
        dbItem: PickerItem,
        assemblyRepo: AssemblyRepository,
        session: SessionPicker){
        var cellFrom = assemblyRepo.getCellById(dbItem.cellId.toString())
        var cellTo = assemblyRepo.getCellByName("less")
        var goods = assemblyRepo.getGoodsById(dbItem.goodsId)
        var movement = MovementFactory.create(
            cellFromId = cellFrom.id,
            cellToId = cellTo.id,
            catalogId = assemblyRepo.getCatalogById(goods.catalogId).id,
            goodsId = goods.id,
            qty = goods.amount.toString(),
            operationType = OperationType.AssemblyMovement,
            entityId = session.id
        )
        val change = ChangeFactory.create(
            entityId = movement.id,
            supplierId = session.supplierId,
            operationType = OperationType.InsertMovement,
            payload = Gson().toJson(movement),
            payloadBefore = Gson().toJson(movement),
        )

        assemblyRepo.insertMovementSync(movement, change)
        assemblyRepo.deleteGoods(goods)
        //Переместить goods
    }
    suspend fun prepareOkItem(
        item: AssemblyItem,
        assemblyRepo: AssemblyRepository,
        outCell: Cell,
        session: SessionPicker
    ) {
        val cellFrom = assemblyRepo.getCellByName(item.cell)
        val movement = MovementFactory.create(
            cellFromId = cellFrom.id,
            cellToId = outCell.id,
            catalogId = item.catalogId,
            goodsId = item.goodsId,
            qty = item.amount.toString(),
            operationType = OperationType.AssemblyMovement,
            entityId = session.id
        )
        val change = ChangeFactory.create(
            entityId = movement.id,
            supplierId = session.supplierId,
            operationType = OperationType.InsertMovement,
            payload = Gson().toJson(movement),
            payloadBefore = Gson().toJson(movement)
        )
        assemblyRepo.insertMovementSync(movement, change)

        val goods = assemblyRepo.getGoodsById(item.goodsId) ?: return
        val updatedGoods = goods.copy(cellId = outCell.id)
        val goodsChange = ChangeFactory.create(
            entityId = goods.id,
            supplierId = session.supplierId,
            operationType = OperationType.UpdateGoods,
            payload = Gson().toJson(updatedGoods),
            payloadBefore = Gson().toJson(goods)
        )
        assemblyRepo.updateGoodsAsync(updatedGoods, goodsChange)
    }

    private suspend fun changeSessionStatus(session: SessionPicker, status: StatusType, assemblyRepo: AssemblyRepository, outCell: Cell) {
        var sessionChange = ChangeFactory.create(
            entityId = session.id,
            supplierId = session.supplierId,
            operationType = OperationType.UpdatePickerSession,
            payload = Gson().toJson(session.copy(status = status.ordinal)),
            payloadBefore = Gson().toJson(session),
        )
        assemblyRepo.updatePickerSessionSync(
            session.copy(status = status.ordinal, outCellId = outCell.id),
            sessionChange
        )
    }
    private suspend fun getPickerItemsAndMappingToAssemblyItems(
        assemblyRepo: AssemblyRepository,
        sessionId: String
    ) : MutableList<AssemblyItem> {
        var temp = assemblyRepo.getPickerItems()
            .filter { item -> item.sessionId == sessionId && item.status == StatusType.Created.ordinal }
        return temp.map { item ->
                var goodsItem = assemblyRepo.getGoodsById(item.goodsId)
                var catalog = assemblyRepo.getCatalogById(goodsItem.catalogId)
                var cell = assemblyRepo.getCellById(item.cellId.toString())
                var barcodes = assemblyRepo.getBarcodes()
                    .filter { item -> item.catalogId == catalog.id }
                    .map { item -> item.name }
                var pickerList: MutableList<com.example.wmswherther.Classes.PickerItem> =
                    mutableListOf(com.example.wmswherther.Classes.PickerItem(catalog.name, barcodes, false))
                //set selection of last element
                print("###########")
                print(item)
                pickerList += getPickerCell(assemblyRepo, cell)
                var lastElement = pickerList[pickerList.lastIndex]
                lastElement.isSelected = true
                pickerList[pickerList.lastIndex] = lastElement
            val reversedPickerList = pickerList.reversed()
            val rootCellName = reversedPickerList.firstOrNull()?.name ?: cell.name
                AssemblyItem(
                    sessionId = sessionId,
                    catalogId = goodsItem.catalogId,
                    assemblyItemId = item.id,
                    goodsId = item.goodsId,
                    amount = goodsItem.amount,
                    cell = rootCellName,
                    name = catalog.name,
                    status = StatusType.Created.ordinal,
                    pickerList = pickerList.reversed()
                )
            }.toMutableList()
    }
    private suspend fun getOutCell(assemblyRepo: AssemblyRepository, outGate: String, session: SessionPicker): Cell {
        var outCell = assemblyRepo.getCellsByName(outGate).firstOrNull()
        if (outCell == null) {
            var cell = CellFactory.create(
                typeCellId = assemblyRepo.getCellTypes().filter { item -> item.type == "Outcome" }.firstOrNull()!!.id,
                parentCellId = null,
                name = outGate
            )
            val change = ChangeFactory.create(
                entityId = cell.id,
                supplierId = session.supplierId,
                operationType = OperationType.InsertMovement,
                payload = Gson().toJson(cell),
                payloadBefore = Gson().toJson(cell),
            )
            outCell = assemblyRepo.insertCellSync(cell, change)
        }
        return assemblyRepo.getCellById(outCell.id)
    }
    suspend fun isOutCellType(assemblyRepo: AssemblyRepository, outGate: String): Boolean {
        val types = assemblyRepo.getCellTypes().filter { cellType -> cellType.type == "outcome" }
        return types.any {
            cellType -> val mask = cellType.mask ?: return@any false
            mask.length == outGate.length &&
                    mask.indices.all { i -> when (mask[i]) {
                        '*' -> outGate[i].isLetter()
                        '#' -> outGate[i].isDigit()
                        else -> mask[i] == outGate[i] }
                    }
        } }
    private suspend fun getPickerCell(
        assemblyRepo: AssemblyRepository,
        startCell: Cell?
    ): List<com.example.wmswherther.Classes.PickerItem> {
        val result = mutableListOf<com.example.wmswherther.Classes.PickerItem>()
        val visitedIds = mutableSetOf<String>() // Защита от бесконечного цикла
        var currentCell: Cell? = startCell

        while (currentCell != null && visitedIds.add(currentCell.id)) {
            result += com.example.wmswherther.Classes.PickerItem(
                name = currentCell.name,
                data = listOf(currentCell.name),
                isSelected = false
            )

            // Останавливаемся, если дошли до picker-ячейки или у текущей ячейки нет родителя
            val parentId = currentCell.parentCellId
            if (isPickerCell(currentCell.name, assemblyRepo) || parentId.isNullOrBlank()) {
                break
            }

            // Получаем родителя (getCellById может вернуть null, если запись удалена из БД)
            currentCell = assemblyRepo.getCellById(parentId)
        }

        return result
    }
    suspend fun updatePickerItemWithSync(
        assemblyRepo: AssemblyRepository,
        sessionId: String,
        updatedItem: PickerItem,
        beforeItem: PickerItem
    ) {
        val session = assemblyRepo.getPickerSessionById(sessionId)
        val change = ChangeFactory.create(
            entityId = updatedItem.id,
            supplierId = session.supplierId,
            operationType = OperationType.UpdatePickerItem, // Используйте вашу константу из OperationType
            payload = Gson().toJson(updatedItem),
            payloadBefore = Gson().toJson(beforeItem)
        )
        // Вызовите метод репозитория, который сохраняет и сущность, и Change в одной транзакции
        assemblyRepo.updatePickerItemAsync(updatedItem, change)
    }
    suspend fun getOutDialogData(
        assemblyRepo: AssemblyRepository,
        sessionId: String
    ): Pair<String?, List<String>> = withContext(Dispatchers.IO) {
        val session = assemblyRepo.getPickerSessionById(sessionId)

        // 1. Получаем предзаполненную ячейку, если в сессии уже есть outCellId
        val prefilledCellName = if (!session.outCellId.isNullOrEmpty()) {
            try {
                assemblyRepo.getCellById(session.outCellId).name
            } catch (e: Exception) {
                null
            }
        } else null

        // 2. Получаем все существующие ячейки с типом Outcome (формат OUT**)
        val outcomeTypeIds = assemblyRepo.getCellTypes()
            .filter { it.type == "Outcome" }
            .map { it.id }
            .toSet()

        val existingOutCells = assemblyRepo.getAllCells() // Убедитесь, что в репозитории есть метод получения всех ячеек (или getCellsByName(""))
            .filter { it.typeCellId in outcomeTypeIds }
            .map { it.name }

        return@withContext Pair(prefilledCellName, existingOutCells)
    }
    }
suspend fun isPickerCell(cell: String, assemblyRepo: AssemblyRepository): Boolean {
    val cells = assemblyRepo.getCellTypes().filter { cellType -> cellType.type == "picker" }

    return cells.any { cellType ->
        val mask = cellType.mask ?: return@any false

        mask.length == cell.length &&
                mask.indices.all { i ->
                    when (mask[i]) {
                        '*' -> cell[i].isLetter()
                        '#' -> cell[i].isDigit()
                        else -> mask[i] == cell[i]
                    }
                }
    }

}
