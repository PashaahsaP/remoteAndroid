package com.example.wmswherther.viewModel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.wmsRemote.data.db.Dao
import com.example.wmswherther.data.db.Entityes.Cell
import com.example.wmsRemote.data.enums.OperationType
import com.example.wmsRemote.data.enums.StatusType
import com.example.wmswherther.Classes.IncomeItem
import com.example.wmswherther.Classes.MoveSessionItem
import com.example.wmswherther.Classes.UiState
import com.example.wmswherther.data.db.Entityes.Barcode
import com.example.wmswherther.data.db.Entityes.Change
import com.example.wmswherther.data.db.Entityes.Goods
import com.example.wmswherther.data.db.Entityes.Movement
import com.example.wmswherther.data.db.Entityes.SessionIncome
import com.example.wmswherther.data.db.Repositories.IncomeRepository
import com.example.wmswherther.data.db.Repositories.MoveeRepository
import com.example.wmswherther.data.factory.CellFactory
import com.example.wmswherther.data.factory.ChangeFactory
import com.example.wmswherther.data.factory.GoodsFactory
import com.example.wmswherther.data.factory.IncomeItemFactory
import com.example.wmswherther.data.factory.MovementFactory
import com.example.wmswherther.data.factory.SessionIncomeFactory
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.random.Random

class IncomeSessionViewModel : ViewModel() {
    private val _items = MutableLiveData<List<IncomeItem>>()
    private val _selectedItem = MutableLiveData<Int>()
    private  val _currentCellName = MutableLiveData<String>()
    private  val _currentCountOfCount = MutableLiveData<Int>()
    private  val _countOfCount = MutableLiveData<Int>()
    private  val _isOverCounter = MutableLiveData<Boolean>()
    private  val _finish = MutableLiveData<Boolean>()

    val items: LiveData<List<IncomeItem>> get() = _items
    val currentCellName: LiveData<String> get() = _currentCellName
    val CurrentCountOfCount: LiveData<Int> get() = _currentCountOfCount
    val CountOfCount: LiveData<Int> get() = _countOfCount
    val IsOverCounter: LiveData<Boolean> get() = _isOverCounter
    val IsFinish: LiveData<Boolean> get() = _finish
    val stack: ArrayDeque<List<IncomeItem>> = ArrayDeque()
    val cellStack: ArrayDeque<String> = ArrayDeque()
    fun setSelection(checked: Boolean) {
        println("in setSelection")
        var list: MutableList<IncomeItem> = mutableListOf()
        if (checked){
            setCurCountOfCount(_countOfCount.value ?: 0)
            items.value?.forEach { item ->
                item.haveCount = if(item.allCount != 0) item.allCount else item.haveCount
                list.add(item)
            }
            updateItems(list)
        }else{
            setCurCountOfCount(0)
            items.value?.forEach { item ->
                item.haveCount = 0
                list.add(item)
            }
            updateItems(list)
        }
        println("in setSelection")
    }
    fun setCounterValidation(isOverFlag: Boolean){
        _isOverCounter.value = isOverFlag
    }
    fun setFinishValidation(isOverFlag: Boolean){
        _finish.value = isOverFlag
    }
    fun setCurCountOfCount(count: Int){
        _currentCountOfCount.value = count
    }
    fun setCountOfCount(count: Int){
        _countOfCount.value = count
    }
    fun updateItems(items: List<IncomeItem>){
        println("in updateItems")
        var sortedCollection : MutableList<IncomeItem> = mutableListOf()
        var teCollection : MutableList<IncomeItem> = mutableListOf()
        var otherCollection : MutableList<IncomeItem> = mutableListOf()
        var counter = 0
        var curCounter = 0
        var isOver = false
        items.forEach { item ->
            if(item.isExpandable){
                teCollection.add(item)
            }else if(!item.isShown){
                teCollection.add(item)
                counter += item.allCount
                if(item.haveCount > item.allCount){
                    isOver = true
                }
                curCounter += item.haveCount
            }else{
                otherCollection.add(item)
                if(item.haveCount > item.allCount){
                    isOver = true
                }
                counter += item.allCount
                curCounter += item.haveCount
            }

        }
        teCollection.forEach { item ->
            sortedCollection.add(item)
        }
        otherCollection.forEach { item ->
            sortedCollection.add(item)
        }
        _items.value = sortedCollection
        setCountOfCount(counter)
        setCurCountOfCount(curCounter)
        setCounterValidation(isOver)
        if(IsOverCounter.value == false && CurrentCountOfCount.value == CountOfCount.value){
            setFinishValidation(true)
        }else{
            setFinishValidation(false)
        }
        println("end updateItems")
    }

    fun getSelectedItem() : Int{
        println("in getSelecteItem")
        var isCorrect = _selectedItem.value
        if (isCorrect != null)
            return isCorrect
        else
            return  0
        println("end getSelecteItem")

    }
    fun setSelectedItem(selectedItemCount: Int){
        println("in setSelectedItem")
        _selectedItem.value = selectedItemCount
        println("end setSelectedItem")
    }
    fun setCellName(cellName: String){
        println("in setCellName")
        _currentCellName.value = cellName
        println("end setCellName")
    }
    /*fun updateCollection(incomeRepo: IncomeRepository, barcode: String?){
        var barcoded = Barcode("","","","",3)
        viewModelScope.launch {
            var result : List<IncomeItem> = mutableListOf()
            withContext(Dispatchers.IO) {
                barcoded = incomeRepo.getBarcodeByName(if (barcode == null) "" else barcode)

            }
            withContext(Dispatchers.Main){
                if(barcoded != null) {
                    var counter = 0
                    _items.value?.forEach { item ->
                        item.isSelected = false//чтобы не было несколько edit text
                        if (item is IncomeItem.GoodsItem &&  item.catalogId == barcoded.catalogId) {
                            item.haveCount = item.haveCount + 1
                            //item.isSelected = true
                            //setSelectedItem(counter)
                        }
                        counter = counter + 1
                        result += item
                    }
                    updateItems(result)
                }
            }
        }
    }*/
    suspend fun loadItems (incomeRepo: IncomeRepository,
                           sessionId: String,
                            cell: Cell) : List<IncomeItem>{
        println("in load items")

        var listOfGoods: List<Pair<Goods?, Cell>> = listOf()
        listOfGoods = incomeRepo.getGoodsAndTheirCells(sessionId)


        var result : List<IncomeItem> = listOf()
        var previousCellId: String = ""
        for (item in listOfGoods){
            var catalog = incomeRepo.getCatalogById(item.first!!.catalogId)
            if (isTE(item.second.name, incomeRepo)){
                var parentCell = incomeRepo.getCellById(item.second.parentCellId.toString())
                var isShown = if(parentCell.name.contains("IN")) true else false
                if(item.second.id != previousCellId){
                    previousCellId = item.second.id

                    result += if(isShown)
                        IncomeItemFactory.createVisibleTE(
                        name = item.second.name,
                        id = item.second.id,
                        parentCellId = item.second.parentCellId.toString(),
                        parentCellName = cell.name,
                        typeCellId = item.second.typeCellId
                    )
                    else
                        IncomeItemFactory.createInvisibleTE(
                            name = item.second.name,
                            id = item.second.id,
                            parentCellId = item.second.parentCellId.toString(),
                            parentCellName = cell.name,
                            typeCellId = item.second.typeCellId
                        )
                }
                result += IncomeItemFactory.createInvisibleGoods(
                    name = catalog!!.name,
                    id = item.first!!.id,
                    catalogId = catalog.id,
                    parentCellId = item.second.id,
                    parentCellName = item.second.name,
                    supplierId = catalog.supplierId,
                    allCount = item.first!!.amount,
                    other = item.first!!.other
                )
            }else{
                result += IncomeItemFactory.createVisibleGoods(
                    name = catalog!!.name,
                    id = item.first!!.id,
                    catalogId = catalog!!.id,
                    parentCellId = cell.id,
                    parentCellName = cell.name,
                    supplierId = catalog!!.supplierId,
                    allCount = item.first!!.amount,
                    other = item.first!!.other
                )
            }
        }
        return  result
        println("end finish session")

    }
    suspend fun finishSession(incomeRepo: IncomeRepository, sessionId: String){
        var session = incomeRepo.getIncomeSessionById(sessionId)

        prepareIncomeItem(incomeRepo, session!!, sessionId)
        updateSession(session, incomeRepo)
        //deleteSession(session, incomeRepo)
    }
    suspend fun finishSessionPartially(incomeRepo: IncomeRepository, sessionId: String): Boolean {
        val session = incomeRepo.getIncomeSessionById(sessionId) ?: return false
        val currentItems = items.value ?: return false

        // 1. Валидация ТЕ: нельзя разделять одну ТЕ на две сессии
        val teNames = currentItems.filterIsInstance<IncomeItem.TEItem>().map { it.teName }.toSet()
        for (teName in teNames) {
            val goodsInTe = currentItems.filterIsInstance<IncomeItem.GoodsItem>()
                .filter { it.parentCellName == teName }

            val hasAnyScanned = goodsInTe.any { it.haveCount > 0 }
            val isAllScanned = goodsInTe.all { it.haveCount >= it.allCount }

            // Если ТЕ начали сканировать, но отсканировали не полностью — прерываем
            if (hasAnyScanned && !isAllScanned) {
                return false
            }
        }

        // 2. Разделяем ТЕ на принятые (поедут в старую сессию) и непринятые (уедут в новую)
        val unacceptedTeNames = teNames.filter { teName ->
            currentItems.filterIsInstance<IncomeItem.GoodsItem>()
                .filter { it.parentCellName == teName }
                .all { it.haveCount == 0 }
        }.toSet()

        // Обрабатываем только ПРИНЯТЫЕ ТЕ для текущей сессии
        currentItems.forEach { item ->
            if (item is IncomeItem.TEItem && item.teName !in unacceptedTeNames) {
                prepareTeItem(item, incomeRepo, session)
            }
            if (item is IncomeItem.NewTEItem) {
                prepareTeItem(item, incomeRepo, session)
            }
        }

        // Обновляем parentCellId для элементов, которые остаются в текущей сессии
        currentItems.forEach { item ->
            if (item.parentCellName !in unacceptedTeNames) {
                val cell = incomeRepo.getCellByName(item.parentCellName)
                item.parentCellId = cell.id
            }
        }

        // Список товаров (Goods), которые нужно перенести в новую сессию
        val goodsForNewSession = mutableListOf<Goods>()

        // 3. Обрабатываем товары
        currentItems.forEach { item ->
            when {
                item is IncomeItem.GoodsItem && item.haveCount == item.allCount -> {
                    prepareEqualItem(incomeRepo, item, session, sessionId)
                }
                item is IncomeItem.GoodsItem && item.haveCount > item.allCount -> {
                    prepareMoreItem(incomeRepo, item, session, sessionId)
                }
                item is IncomeItem.GoodsItem && item.haveCount < item.allCount -> {
                    val remainderGoods = preparePartiallyLessItem(
                        incomeRepo = incomeRepo,
                        goodsItem = item,
                        session = session,
                        sessionId = sessionId,
                        isUnacceptedTe = item.parentCellName in unacceptedTeNames
                    )
                    if (remainderGoods != null) {
                        goodsForNewSession.add(remainderGoods)
                    }
                }
                item is IncomeItem.NewGoodsItem -> {
                    prepareMoreNewItem(incomeRepo, item, session, sessionId)
                }
            }
        }

        // 4. Если есть непринятый остаток — создаем новую сессию с привязкой other = session.id
        if (goodsForNewSession.isNotEmpty()) {
            val newSession = SessionIncomeFactory.create(
                supplierId = session.supplierId,
                incomeCellId = session.incomeCellId,
                toCellId = session.toCellId
            ).copy(other = session.id)

            val newSessionChange = ChangeFactory.create(
                entityId = newSession.id,
                supplierId = newSession.supplierId,
                operationType = OperationType.InsertIncomeSession, // проверьте название enum
                payload = Gson().toJson(newSession),
                payloadBefore = Gson().toJson(newSession)
            )
            incomeRepo.insertIncomeSessionAsync(newSession, newSessionChange)

            // Привязываем все остатки к новой сессии
            for (remGoods in goodsForNewSession) {
                val newIncomeItem = IncomeItemFactory.create(
                    sessionId = newSession.id,
                    goodsId = remGoods.id
                )
                val newItemChange = ChangeFactory.create(
                    entityId = newIncomeItem.id,
                    supplierId = newSession.supplierId,
                    operationType = OperationType.InsertIncomeItem, // проверьте название enum
                    payload = Gson().toJson(newIncomeItem),
                    payloadBefore = Gson().toJson(newIncomeItem)
                )
                incomeRepo.insertIncomeItemAsync(newIncomeItem, newItemChange)
            }
        }

        // 5. Закрываем и удаляем старую сессию (как при обычном завершении)
        updateSession(session, incomeRepo)
        //deleteSession(session, incomeRepo)
        return true
    }
    private suspend fun preparePartiallyLessItem(
        incomeRepo: IncomeRepository,
        goodsItem: IncomeItem.GoodsItem,
        session: SessionIncome,
        sessionId: String,
        isUnacceptedTe: Boolean
    ): Goods? {
        val goods = incomeRepo.getGoodsById(goodsItem.id) ?: return null
        val remainderAmount = goodsItem.allCount - goodsItem.haveCount
        val originalCellId = goods.cellId

        if (goodsItem.haveCount == 0) {
            // Ничего не приняли в текущей сессии — удаляем старую запись Goods
            val time = System.currentTimeMillis()
            val removeChange = ChangeFactory.create(
                entityId = goods.id,
                supplierId = session.supplierId,
                operationType = OperationType.DeleteGoods,
                payload = Gson().toJson(goods.copy(updatedAt = time)),
                payloadBefore = Gson().toJson(goods)
            )
            incomeRepo.deleteGoodsAsync(goods.copy(updatedAt = time), removeChange)
        } else {
            // Приняли часть: складываем с товаром в целевой ячейке или активируем
            val finalGoodsId = mergeOrActivateGoodsInCell(
                incomeRepo = incomeRepo,
                session = session,
                catalogId = goodsItem.catalogId,
                targetCellId = goodsItem.parentCellId,
                acceptedAmount = goodsItem.haveCount,
                sourceGoods = goods,
                goods.other
            )

            val incomeCell = incomeRepo.getCellByName("income")
            val innerMovement = MovementFactory.create(
                cellFromId = incomeCell.id,
                cellToId = session.incomeCellId.toString(),
                catalogId = goodsItem.catalogId,
                goodsId = finalGoodsId,
                qty = goodsItem.haveCount.toString(),
                operationType = OperationType.IncomeMovement,
                entityId = sessionId
            )
            val movementChange = ChangeFactory.create(
                entityId = innerMovement.id,
                supplierId = session.supplierId,
                operationType = OperationType.InsertMovement,
                payload = Gson().toJson(innerMovement),
                payloadBefore = Gson().toJson(innerMovement)
            )
            incomeRepo.insertMovementAsync(innerMovement, movementChange)
        }

        // Непринятый остаток (isAvailable = false) не складываем с доступными товарами,
        // а создаем отдельной записью для новой сессии приемки
        if (remainderAmount > 0) {
            val newGoods = GoodsFactory.create(
                amount = remainderAmount,
                cellId = if (isUnacceptedTe) originalCellId else (session.incomeCellId ?: originalCellId),
                catalogId = goodsItem.catalogId,
                isAvailable = false
            ).copy(other = goods.other)
            val newGoodsChange = ChangeFactory.create(
                payload = Gson().toJson(newGoods),
                payloadBefore = Gson().toJson(newGoods),
                entityId = newGoods.id,
                supplierId = session.supplierId,
                operationType = OperationType.InsertGoods
            )
            incomeRepo.insertGoodsAsync(newGoods, newGoodsChange)
            return newGoods
        }

        return null
    }
    private suspend fun prepareIncomeItem(
        incomeRepo: IncomeRepository,
        session: SessionIncome,
        sessionId: String
    ) {
        items.value?.forEach { item ->
            // обновить ячейки и id  чтобы дальше для простых элементов их(parentCellId) обновить
            if(item is IncomeItem.TEItem){
                prepareTeItem(item, incomeRepo, session)
            }
            if(item is IncomeItem.NewTEItem){
                prepareTeItem(item, incomeRepo, session)
            }


        }
        items.value?.forEach { item ->
            var cell = incomeRepo.getCellByName(item.parentCellName)
            item.parentCellId = cell.id
        }

        items.value?.forEach { item ->
            // TODO добавить обновление id ячейки у goods
            if (item.haveCount == item.allCount && item is IncomeItem.GoodsItem) {
                prepareEqualItem(incomeRepo, item, session, sessionId)
            }
            if (item.haveCount > item.allCount && item is IncomeItem.GoodsItem) {
                prepareMoreItem(incomeRepo, item, session, sessionId)
            }
            if (item.haveCount < item.allCount && item is IncomeItem.GoodsItem) {
                prepareLessItem(incomeRepo, item, session, sessionId)
            }
            if(item is IncomeItem.NewGoodsItem){
                prepareMoreNewItem(incomeRepo, item, session, sessionId)
            }


        }

    }
    private suspend fun prepareTeItem(
        incomeItem: IncomeItem,
        incomeRepo: IncomeRepository,
        session: SessionIncome
    ) {
            // Добавить все те
        var cell : Cell = CellFactory.create("","","")
        var teName = ""
        if(incomeItem is IncomeItem.TEItem) {
            cell = incomeRepo.getCellByName(incomeItem.teName)
            teName = incomeItem.teName
        }
        if(incomeItem is IncomeItem.NewTEItem) {
            cell = incomeRepo.getCellByName(incomeItem.teName)
            teName = incomeItem.teName
        }


            if(cell == null){
                var types = incomeRepo.getCellTypes()
                var type = types.first { inner ->
                    inner.mask?.length == teName.length &&
                            inner.mask.indices.all { i ->
                                when (inner.mask[i]) {
                                    '#' -> teName[i].isDigit()
                                    '*' -> teName[i].isLetter()
                                    else -> teName[i] == inner.mask[i]
                                }
                            }
                }
                var parentCell = incomeRepo.getCellByName(incomeItem.parentCellName)
                cell = CellFactory.create(
                    typeCellId = type.id,
                    parentCellId = parentCell.id,
                    name = teName
                )
                var change = ChangeFactory.create(
                    payload = Gson().toJson(cell),
                    payloadBefore = Gson().toJson(cell),
                    entityId = cell.id,
                    supplierId = session.supplierId,
                    operationType = OperationType.InsertCell
                )
                incomeRepo.insertCellAsync(cell, change)
            }else{
                var parentCell = incomeRepo.getCellByName(incomeItem.parentCellName)
                var newCell = CellFactory.create(cell.typeCellId, parentCell.id, cell.name)
                var change = ChangeFactory.create(
                    payload = Gson().toJson(newCell),
                    payloadBefore = Gson().toJson(cell.copy(parentCellId = parentCell.id)),
                    entityId = cell.id,
                    supplierId = session.supplierId,
                    operationType = OperationType.UpdateCell
                )
                incomeRepo.updateCellAsync(cell, change)
            }
        }
    }

    private suspend fun updateSession(
        session: SessionIncome,
        incomeRepo: IncomeRepository
    ) {
        var newSession = session.copy(status = StatusType.Finished.ordinal, finishedAt = System.currentTimeMillis(), updatedAt = System.currentTimeMillis())
        var sessionChange = ChangeFactory.create(
            entityId = session.id,
            supplierId = session.supplierId,
            operationType = OperationType.UpdateIncomeSession,
            payload = Gson().toJson(newSession),
            payloadBefore = Gson().toJson(session)

        )

        incomeRepo.updateIncomeSessionAsync(
            newSession,
            change = sessionChange
        )
    }
    private suspend fun deleteSession(
        session: SessionIncome,
        incomeRepo: IncomeRepository
    ) {
        var sessionChange = ChangeFactory.create(
            entityId = session.id,
            supplierId = session.supplierId,
            operationType = OperationType.DeleteIncomeSession,
            payload = Gson().toJson(session),
            payloadBefore = Gson().toJson(session)

        )

        incomeRepo.deleteIncomeSessionAsync(
            session,
            change = sessionChange
        )
    }

    private suspend fun prepareLessItem(
        incomeRepo: IncomeRepository,
        goodsId: IncomeItem.GoodsItem,
        session: SessionIncome,
        sessionId: String
    ) {
        println("in prepareLessItem")
        var goods = incomeRepo.getGoodsById(goodsId.id)
        // если больше то
        // создать перемещение в Less
        var incomeCell = incomeRepo.getCellByName("income")
        var cellLess = incomeRepo.getCellByName("less")
        var diffMove = MovementFactory.create(
            cellFromId = incomeCell!!.id,
            cellToId = cellLess.id,
            catalogId = goodsId.catalogId,
            goodsId = goods!!.id,
            qty = (goodsId.allCount - goodsId.haveCount).toString(),
            operationType = OperationType.LessMovement,
            entityId = goodsId.id
        )
        var moreChange = ChangeFactory.create(
            entityId = diffMove.id,
            supplierId = session.supplierId,
            operationType = OperationType.InsertMovement,
            payload = Gson().toJson(diffMove),
            payloadBefore =  Gson().toJson(diffMove),
        )

        incomeRepo.insertMovementAsync(diffMove, moreChange)
        // увеличить количество товара в основном goods
        // обновить статус goods
        var updateGoodsChange = ChangeFactory.create(
            entityId = goodsId.id,
            supplierId = session.supplierId,
            operationType = OperationType.UpdateGoods,
            payload = Gson().toJson(goods.copy(amount = goodsId.haveCount, isAvailable = true, cellId =  goodsId.parentCellId)),
            payloadBefore = Gson().toJson(goods)
        )
        incomeRepo.updateGoodsAsync(
            goods.copy(amount = goodsId.haveCount, isAvailable = true, cellId =  goodsId.parentCellId),
            updateGoodsChange
        )

        // создать перемещение
        // если количество равно 0 то удалить goods
        if (goodsId.haveCount == 0) {
            var removeChange = ChangeFactory.create(
                entityId = goods.id,
                supplierId = session.supplierId,
                operationType = OperationType.DeleteGoods,
                payload = Gson().toJson(goods),
                payloadBefore = Gson().toJson(goods)
            )
            incomeRepo.deleteGoodsAsync(goods = goods, change = removeChange)
        } else {
            var incomeCell = incomeRepo.getCellByName("income")
            var innerMovement = MovementFactory.create(
                cellFromId = incomeCell.id,
                cellToId = session.incomeCellId.toString(),
                catalogId = goodsId.catalogId,
                goodsId = goodsId.id,
                qty = goodsId.haveCount.toString(),
                operationType = OperationType.IncomeMovement,
                entityId = sessionId
            )
            var movementChange = ChangeFactory.create(
                entityId = innerMovement.id,
                supplierId = session.supplierId,
                operationType = OperationType.InsertMovement,
                payload = Gson().toJson(innerMovement),
                payloadBefore =  Gson().toJson(innerMovement),
            )
            incomeRepo.insertMovementAsync(innerMovement, movementChange)
        }
        println("end prepareLessItem")
    }

private suspend fun prepareMoreItem(
    incomeRepo: IncomeRepository,
    goodsItem: IncomeItem.GoodsItem,
    session: SessionIncome,
    sessionId: String
) {
    val goods = incomeRepo.getGoodsById(goodsItem.id) ?: return
    val cellMore = incomeRepo.getCellByName("more")

    val finalGoodsId = mergeOrActivateGoodsInCell(
        incomeRepo = incomeRepo,
        session = session,
        catalogId = goodsItem.catalogId,
        targetCellId = goodsItem.parentCellId,
        acceptedAmount = goodsItem.haveCount,
        sourceGoods = goods,
        goods.other
    )

    val diffMove = MovementFactory.create(
        cellFromId = cellMore.id,
        cellToId = goodsItem.parentCellId,
        catalogId = goodsItem.catalogId,
        goodsId = finalGoodsId,
        qty = (goodsItem.haveCount - goodsItem.allCount).toString(),
        operationType = OperationType.MoreMovement,
        entityId = goodsItem.id
    )
    val moreChange = ChangeFactory.create(
        entityId = diffMove.id,
        supplierId = session.supplierId,
        operationType = OperationType.InsertMovement,
        payload = Gson().toJson(diffMove),
        payloadBefore = Gson().toJson(diffMove)
    )
    incomeRepo.insertMovementAsync(diffMove, moreChange)

    val incomeCell = incomeRepo.getCellByName("income")
    val innerMovement = MovementFactory.create(
        cellFromId = incomeCell.id,
        cellToId = session.incomeCellId.toString(),
        catalogId = goodsItem.catalogId,
        goodsId = finalGoodsId,
        qty = goodsItem.haveCount.toString(),
        operationType = OperationType.IncomeMovement,
        entityId = sessionId
    )
    val movementChange = ChangeFactory.create(
        entityId = innerMovement.id,
        supplierId = session.supplierId,
        operationType = OperationType.InsertMovement,
        payload = Gson().toJson(innerMovement),
        payloadBefore = Gson().toJson(innerMovement)
    )
    incomeRepo.insertMovementAsync(innerMovement, movementChange)
}

private suspend fun prepareMoreNewItem(
    incomeRepo: IncomeRepository,
    goodsItem: IncomeItem.NewGoodsItem,
    session: SessionIncome,
    sessionId: String
) {
    val finalGoodsId = mergeOrActivateGoodsInCell(
        incomeRepo = incomeRepo,
        session = session,
        catalogId = goodsItem.catalogId,
        targetCellId = goodsItem.parentCellId,
        acceptedAmount = goodsItem.haveCount,
        sourceGoods = null,
        sourceOther = goodsItem.other// Нового товара еще нет в БД
    )

    val cellMore = incomeRepo.getCellByName("more")
    val diffMove = MovementFactory.create(
        cellFromId = cellMore.id,
        cellToId = goodsItem.parentCellId,
        catalogId = goodsItem.catalogId,
        goodsId = finalGoodsId,
        qty = (goodsItem.haveCount - goodsItem.allCount).toString(),
        operationType = OperationType.MoreMovement,
        entityId = finalGoodsId
    )
    val moreChange = ChangeFactory.create(
        entityId = diffMove.id,
        supplierId = session.supplierId,
        operationType = OperationType.InsertMovement,
        payload = Gson().toJson(diffMove),
        payloadBefore = Gson().toJson(diffMove)
    )
    incomeRepo.insertMovementAsync(diffMove, moreChange)

    val incomeCell = incomeRepo.getCellByName("income")
    val innerMovement = MovementFactory.create(
        cellFromId = incomeCell.id,
        cellToId = session.incomeCellId.toString(),
        catalogId = goodsItem.catalogId,
        goodsId = finalGoodsId,
        qty = goodsItem.haveCount.toString(),
        operationType = OperationType.IncomeMovement,
        entityId = sessionId
    )
    val movementChange = ChangeFactory.create(
        entityId = innerMovement.id,
        supplierId = session.supplierId,
        operationType = OperationType.InsertMovement,
        payload = Gson().toJson(innerMovement),
        payloadBefore = Gson().toJson(innerMovement)
    )
    incomeRepo.insertMovementAsync(innerMovement, movementChange)
}


private suspend fun prepareEqualItem(
    incomeRepo: IncomeRepository,
    goodsItem: IncomeItem.GoodsItem,
    session: SessionIncome,
    sessionId: String
) {
    val innerGoods = incomeRepo.getGoodsById(goodsItem.id) ?: return

    val finalGoodsId = mergeOrActivateGoodsInCell(
        incomeRepo = incomeRepo,
        session = session,
        catalogId = innerGoods.catalogId,
        targetCellId = goodsItem.parentCellId,
        acceptedAmount = innerGoods.amount,
        sourceGoods = innerGoods,
        sourceOther = innerGoods.other
    )

    val incomeCell = incomeRepo.getCellByName("income")
    val toCellId = session.toCellId?.toString() ?: session.incomeCellId.toString()
    val innerMovement = MovementFactory.create(
        cellFromId = incomeCell.id,
        cellToId = toCellId,
        catalogId = innerGoods.catalogId,
        goodsId = finalGoodsId,
        qty = innerGoods.amount.toString(),
        operationType = OperationType.IncomeMovement,
        entityId = sessionId
    )
    val movementChange = ChangeFactory.create(
        entityId = innerMovement.id,
        supplierId = session.supplierId,
        operationType = OperationType.InsertMovement,
        payload = Gson().toJson(innerMovement),
        payloadBefore = Gson().toJson(innerMovement)
    )
    incomeRepo.insertMovementAsync(innerMovement, movementChange)
}
private fun isSameOther(other1: String?, other2: String?): Boolean {
    val norm1 = other1?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    val norm2 = other2?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
    return norm1 == norm2
}

private suspend fun mergeOrActivateGoodsInCell(
    incomeRepo: IncomeRepository,
    session: SessionIncome,
    catalogId: String,
    targetCellId: String,
    acceptedAmount: Int,
    sourceGoods: Goods?,
    sourceOther: String? // null, если это NewGoodsItem
): String {
    // Получаем все товары в целевой ячейке (проверьте название метода в IncomeRepository)
    val goodsInTargetCell = incomeRepo.getGoodsByCellId(targetCellId)

    // Ищем существующий ДОСТУПНЫЙ товар с таким же catalogId
    val existingGoods = goodsInTargetCell.firstOrNull {
        it.catalogId == catalogId &&
                it.isAvailable &&
                it.id != sourceGoods?.id &&
                isSameOther(it.other, sourceOther) // <-- ПРОВЕРЯЕМ СОВПАДЕНИЕ other
    }

    return if (existingGoods != null) {
        // 1. Аналог updateGoodsInDestinationCell: складываем количество с товаром в ячейке
        val mergedGoods = existingGoods.copy(
            amount = existingGoods.amount + acceptedAmount,
            updatedAt = System.currentTimeMillis()
        )
        val updateChange = ChangeFactory.create(
            entityId = existingGoods.id,
            supplierId = session.supplierId,
            operationType = OperationType.UpdateGoods,
            payload = Gson().toJson(mergedGoods),
            payloadBefore = Gson().toJson(existingGoods)
        )
        incomeRepo.updateGoodsAsync(mergedGoods, updateChange)

        // 2. Аналог updateOrRemoveGoodsInSource: если была исходная запись сессии — удаляем её, чтобы не плодить дубли
        if (sourceGoods != null) {
            val time = System.currentTimeMillis()
            val deleteChange = ChangeFactory.create(
                entityId = sourceGoods.id,
                supplierId = session.supplierId,
                operationType = OperationType.DeleteGoods,
                payload = Gson().toJson(sourceGoods.copy(updatedAt = time)),
                payloadBefore = Gson().toJson(sourceGoods)
            )
            incomeRepo.deleteGoodsAsync(sourceGoods.copy(updatedAt = time), deleteChange)
        }

        existingGoods.id // Возвращаем ID итоговой записи для Movement
    } else {
        // В ячейке такого товара еще нет — переводим текущий в доступный или создаем новый
        if (sourceGoods != null) {
            val activatedGoods = sourceGoods.copy(
                amount = acceptedAmount,
                isAvailable = true,
                cellId = targetCellId,
                updatedAt = System.currentTimeMillis(),
                other = sourceOther ?: sourceGoods.other
            )
            val updateChange = ChangeFactory.create(
                entityId = sourceGoods.id,
                supplierId = session.supplierId,
                operationType = OperationType.UpdateGoods,
                payload = Gson().toJson(activatedGoods),
                payloadBefore = Gson().toJson(sourceGoods)
            )
            incomeRepo.updateGoodsAsync(activatedGoods, updateChange)
            sourceGoods.id
        } else {
            val newGoods = GoodsFactory.create(
                amount = acceptedAmount,
                cellId = targetCellId,
                catalogId = catalogId,
                isAvailable = true
            ).copy(other = sourceOther)
            val insertChange = ChangeFactory.create(
                entityId = newGoods.id,
                supplierId = session.supplierId,
                operationType = OperationType.InsertGoods,
                payload = Gson().toJson(newGoods),
                payloadBefore = Gson().toJson(newGoods)
            )
            incomeRepo.insertGoodsAsync(newGoods, insertChange)
            newGoods.id
        }
    }
}


suspend fun isTE(cell: String, incomeRepo: IncomeRepository): Boolean {
    val cells = incomeRepo.getTETypes()
    println(cells)
    var result = cells.any { cellType ->
        val mask = cellType.mask ?: return@any false

        mask.length == cell.length &&
                mask.indices.all { i ->
                    when (mask[i]) {
                        '#' -> cell[i].isDigit()
                        else -> mask[i] == cell[i]
                    }
                }
    }
    println(result)
    println("##############")
    return result

}