package com.example.wmswherther.Adapters

import android.annotation.SuppressLint
import android.content.Context
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.text.isDigitsOnly
import androidx.core.view.setPadding
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import com.example.wmsRemote.R
import com.example.wmsRemote.isBoxTE
import com.example.wmswherther.Classes.IncomeItem
import com.example.wmswherther.Classes.UiState
import com.example.wmswherther.data.factory.IncomeItemFactory
import com.example.wmswherther.viewModel.IncomeSessionViewModel
import com.example.wmswherther.viewModel.MainViewModel

class IncomeSessionAdapter(
    var data: List<IncomeItem>,
    var recyclerView: RecyclerView,
    var localViewModel: IncomeSessionViewModel,
    var activity: FragmentActivity,
    var viewModel: MainViewModel
):  RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var barcodeBuffer = StringBuilder()
    override fun getItemViewType(position: Int): Int {
        if(data[position].isSelected == true){
            return 1
        }else if (data[position].isExpandable && data[position].isExpanded){
            return 2
        }else if (data[position].isExpandable && data[position].isExpanded == false){
            return 3
        }else if (data[position].isShown == false){
            return 4
        }

        return 0
    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            0 -> {
                val view = inflater.inflate(R.layout.income_session, parent, false)
                IncomeSessionViewHolder(view)
            }
            1 -> {
                val view = inflater.inflate(R.layout.income_session_selected, parent, false)
                IncomeSessionSelectedViewHolder(view)
            }
            2 -> {
                val view = inflater.inflate(R.layout.income_session_expanded, parent, false)
                IncomeSessionExpandedViewHolder(view)
            }
            3 -> {
                val view = inflater.inflate(R.layout.income_session_collapsed, parent, false)
                IncomeSessionCollapsedViewHolder(view)
            }
            4 -> {
                val view = inflater.inflate(R.layout.income_session_invisible, parent, false)
                IncomeSessionInvisibleViewHolder(view)
            }
            else -> throw IllegalArgumentException("Invalid view type")
        }
    }

    override fun  onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = data[position]
        when (holder) {
            is IncomeSessionViewHolder -> {
                var counter = 0
                var listIncome : List<IncomeItem> = listOf()
                holder.container.setOnClickListener {

                    localViewModel.items.value?.forEach{ item ->
                        item.isSelected = false
                        if(counter == position){
                            item.isSelected = true
                        }
                        listIncome+= item
                        counter = counter + 1
                    }
                    localViewModel.setSelectedItem(position)
                    localViewModel.updateItems(listIncome)

                }
                holder.container.setOnLongClickListener {
                    val view = LayoutInflater.from(activity)
                        .inflate(R.layout.dialog, null)
                    val btnYes = view.findViewById<Button>(R.id.btnYes)
                    val btnNo = view.findViewById<Button>(R.id.btnNo)

                    var dialog = AlertDialog.Builder(activity)
                            .setView(view)
                            .create()

                    btnYes.setOnClickListener {
                        var newData: MutableList<IncomeItem> = mutableListOf()
                        var allData: MutableList<IncomeItem> = mutableListOf()

                        if(localViewModel.stack.size == 0) {
                            localViewModel.items.value?.forEach { innerItem ->

                                if (innerItem.getCatalogIdOfItem() != item.getCatalogIdOfItem()
                                    || (innerItem.getCatalogIdOfItem() == item.getCatalogIdOfItem()
                                            && localViewModel.currentCellName.value != item.parentCellName)) {
                                    newData += innerItem
                                }
                            }
                        }else{
                            localViewModel.items.value?.forEach { innerItem ->
                                if (innerItem.getCatalogIdOfItem() != item.getCatalogIdOfItem()
                                    || (innerItem.getCatalogIdOfItem() == item.getCatalogIdOfItem()
                                            && localViewModel.currentCellName.value != innerItem.parentCellName)) {
                                    newData += innerItem
                                }
                            }

                            var value = localViewModel.stack.removeLast().toList()
                            value.forEach { innerItem->
                                if (innerItem.getCatalogIdOfItem() != item.getCatalogIdOfItem()
                                    || (innerItem.getCatalogIdOfItem() == item.getCatalogIdOfItem()
                                            && localViewModel.currentCellName.value != innerItem.parentCellName)) {
                                    allData += innerItem
                                }
                            }
                            localViewModel.stack.addLast(allData)
                        }
                        localViewModel.updateItems(newData.toList())
                        //TODO удалить запись из коллекции. Надо искать элемент который в текущей те и по id
                    }
                    btnNo.setOnClickListener {
                        dialog.dismiss()
                    }


                    dialog.show()



                    true
                }
                holder.tvLeft.setTextColor(ContextCompat.getColor(activity, R.color.black))
                holder.tvRight.setTextColor(ContextCompat.getColor(activity, R.color.black))
                holder.tvTE.setTextColor(ContextCompat.getColor(activity, R.color.regularBack))
                if(item.haveCount > item.allCount) {
                    holder.tvLeft.setTextColor(ContextCompat.getColor(activity, R.color.regularRed))
                    holder.tvRight.setTextColor(ContextCompat.getColor(activity, R.color.regularRed))
                }
                if (item.teCount != 0){
                    holder.tvTE.setTextColor(ContextCompat.getColor(activity, R.color.regularRed))
                    holder.tvTE.text
                }
                holder.bind(item)
            }
            is IncomeSessionSelectedViewHolder -> {
                holder.etSelectedCount.setOnKeyListener{ _, keyCode, event ->
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        val char = event.unicodeChar.toChar()

                        if (char == '\n') { // Enter — значит скан закончен
                            val scannedBarcode = barcodeBuffer.toString().trim()
                            barcodeBuffer.clear()
                            var t = holder.etSelectedCount.text.trim().toString()
                            var counter = 0
                            var listIncome : List<IncomeItem> = listOf()
                            var count = if(t != "" && t.isDigitsOnly()) t.toInt() else 0
                            localViewModel.items.value?.forEach{ item ->
                                item.isSelected = false
                                if(counter == position){
                                    item.haveCount = count

                                    if((viewModel.uiState.value as UiState.IncomeSessionMenu).isTEModeActive){
                                        item.teCount = count
                                    }
                                }
                                listIncome+= item
                                counter = counter + 1
                            }
                            localViewModel.updateItems(listIncome)
                            return@setOnKeyListener true
                        }
                    }
                    false
                }
                if(item.haveCount > item.allCount) {
                    holder.tvLeft.setTextColor(ContextCompat.getColor(activity, R.color.regularRed))
                    holder.tvRight.setTextColor(
                        ContextCompat.getColor(
                            activity,
                            R.color.regularRed
                        )
                    )
                    holder.etSelectedCount.setTextColor(
                        ContextCompat.getColor(
                            activity,
                            R.color.regularRed
                        )
                    )
                }
                holder.bind(item)
            }
            is IncomeSessionExpandedViewHolder -> {
                holder.tvLeft.text = item.getName()
                holder.container.setOnClickListener {
                    val currentTeName = item.getName()
                    val currentItems = localViewModel.items.value.orEmpty()

                    // 1. Выносим подсчет ДО циклов и исправляем item вместо elem
                    // Считаем только товары, которые лежат непосредственно в этой ТЕ
                    val childGoods = currentItems.filter {
                        (it is IncomeItem.GoodsItem || it is IncomeItem.NewGoodsItem) &&
                                it.parentCellName == currentTeName
                    }
                    val have = childGoods.sumOf { it.haveCount }
                    val total = childGoods.sumOf { it.allCount }

                    // Достаем предыдущий экран из стека
                    val previousStackList = localViewModel.stack.removeLast().toList()
                    localViewModel.cellStack.removeLast()
                    localViewModel.setCellName(localViewModel.cellStack.last())

                    // 2. Обновляем элементы предыдущего списка
                    for (elem in previousStackList) {
                        // Если это сама ТЕ, из которой мы только что вышли
                        if (elem.getName() == currentTeName && (elem is IncomeItem.TEItem || elem is IncomeItem.NewTEItem)) {
                            elem.isExpanded = false
                            // Если все товары внутри собраны (и список не пуст) -> 1, иначе -> 0
                            elem.haveCount = if (total > 0 && have >= total) 1 else 0
                        }

                        // Прячем дочерние элементы, которые лежали внутри этой ТЕ
                        if (elem.parentCellName == currentTeName) {
                            elem.isExpanded = false
                            elem.isShown = false
                        }

                        // Переносим обновленное количество (haveCount) из текущего списка в стек
                        if (elem is IncomeItem.GoodsItem || elem is IncomeItem.NewGoodsItem) {
                            val updatedChild = currentItems.find {
                                it.getCatalogIdOfItem() == elem.getCatalogIdOfItem() &&
                                        it.parentCellName == elem.parentCellName
                            }
                            if (updatedChild != null) {
                                elem.haveCount = updatedChild.haveCount
                                elem.teCount = updatedChild.teCount
                            }
                        }
                    }

                    // Если в ТЕ отсканировали НОВЫЙ товар, которого еще не было в previousStackList,
                    // его нужно добавить в общий список (скрытым), иначе при выходе он потеряется (см. ваш TODO внизу файла!)
                    val resultList = previousStackList.toMutableList()
                    for (curr in currentItems) {
                        if (curr.parentCellName == currentTeName) {
                            val existsInStack = previousStackList.any {
                                it.getCatalogIdOfItem() == curr.getCatalogIdOfItem() &&
                                        it.parentCellName == curr.parentCellName
                            }
                            if (!existsInStack) {
                                curr.isExpanded = false
                                curr.isShown = false
                                resultList.add(curr)
                            }
                        }
                    }

                    localViewModel.updateItems(resultList)
                }
            }
            is IncomeSessionCollapsedViewHolder ->{
                holder.tvLeft.text = item.getName()
                holder.tvCount.text = "${item.haveCount}/${item.allCount}"
                holder.container.setOnClickListener {
                    var value = localViewModel.items.value!!.toList()
                    localViewModel.stack.addLast(value)
                    var list: MutableList<IncomeItem> = mutableListOf()
                    localViewModel.setCellName(item.getName())
                    localViewModel.cellStack.addLast(localViewModel.currentCellName.value.toString())
                    item.isExpanded = true
                    list.add(item) // add te
                    localViewModel.items.value?.forEach { elem ->
                        if(elem.parentCellName == item.getName()){
                            elem.isExpanded = true
                            elem.isShown = true
                            list.add(elem)
                        }
                    }
                    localViewModel.updateItems(list.toList())
                }
                holder.container.setOnLongClickListener {

                    var dialog = android.app.AlertDialog.Builder(activity)
                        .create()
                    var titleText = TextView(activity)
                    var contentText = TextView(activity)
                    var containerLocal = LinearLayout (activity)
                    containerLocal.addView(titleText)
                    containerLocal.addView(contentText)
                    containerLocal.orientation = LinearLayout.VERTICAL
                    titleText.setPadding(30)
                    titleText.setText("Удаление")
                    contentText.setPadding(30)
                    contentText.setText("Удалить вложенные элементы?")
                    dialog.setButton(android.app.AlertDialog.BUTTON_POSITIVE, "Да") { _, _ ->
                        var newCollection : MutableList<IncomeItem> = mutableListOf()
                        localViewModel.items.value?.forEach { localItem->
                            if (item.getName() != localItem.parentCellName){
                                newCollection += localItem
                            }
                        }
                        localViewModel.updateItems(newCollection)
                    }
                    dialog.setButton(android.app.AlertDialog.BUTTON_NEGATIVE, "Нет") { dialogInterface, _ ->
                        var newCollection : MutableList<IncomeItem> = mutableListOf()
                        //удаление те
                        localViewModel.items.value?.forEach { localItem->

                            if (item.getName() != localItem.getName()){
                                if(item.getName() == localItem.parentCellName){
                                    localItem.parentCellName = localViewModel.currentCellName.value.toString()
                                    localItem.isShown = true
                                    newCollection += localItem
                                }else{
                                    newCollection += localItem
                                }
                            }
                        }
                        // сложение дубликатов



                        var goodsItems : List<IncomeItem.GoodsItem> = newCollection.filterIsInstance<IncomeItem.GoodsItem>()
                        var newGoodsItems : List<IncomeItem.NewGoodsItem> = newCollection.filterIsInstance<IncomeItem.NewGoodsItem>()
                        var result: MutableList<IncomeItem> = mutableListOf()
                        goodsItems
                            .groupBy { Pair(it.catalogId, it.other) }
                            .map { (id, group) ->
                                IncomeItemFactory.createGroupingGoods(
                                    goods = group.first(),
                                    haveCount = group.sumOf { it.haveCount },
                                    allCount = group.sumOf { it.allCount },
                                    teCount = group.sumOf { it.teCount }
                                )

                            }.forEach { item -> result += item }

                        newGoodsItems
                            .groupBy { Pair(it.catalogId, it.other) }
                            .map { (id, group) ->
                                IncomeItemFactory.createGroupingNewGoods(
                                    goods = group.first(),
                                    haveCount = group.sumOf { it.haveCount },
                                    allCount = group.sumOf { it.allCount },
                                    teCount = group.sumOf { it.teCount }
                                )

                            }.forEach { item -> result += item }


                        localViewModel.updateItems(result)
                        //TODO Удалить те, а для элементов назначить те, как и у остальных
                        dialogInterface.dismiss()
                    }
                    dialog.setButton(android.app.AlertDialog.BUTTON_NEUTRAL, "Отмена") { dialogInterface, _ ->
                        dialogInterface.dismiss()
                    }
                    dialog.setOnCancelListener {
                        viewModel.setActiveUi((viewModel.uiState.value as UiState.IncomeSessionMenu).copy(isTEModeActive = true))
                    }

                    dialog.setView(containerLocal)
                    dialog.show()
                    true
                }

            }
        }

    }




//TODO не получается корректно добавлять те внутри других те, но вроде работает сканирование добавление элементов
//TODO если отсканировал и вышел из те, то почему то пропадают элементы. При добавлении новой те внутри те неправильный порядок те
    override fun getItemCount(): Int {
        return data.count()
    }

    @SuppressLint("NotifyDataSetChanged")
    fun updateCollection(items: List<IncomeItem>, selectedItem: Int){
        data = items
        notifyDataSetChanged()
        focusOnItem(recyclerView, selectedItem)
    }

}
fun focusOnItem(recyclerView: RecyclerView, position: Int) {
    recyclerView.post {
        val vh = recyclerView.findViewHolderForAdapterPosition(position)
        if (vh is IncomeSessionSelectedViewHolder) {
            vh.etSelectedCount.requestFocus()
            vh.etSelectedCount.post {
                vh.etSelectedCount.selectAll()
                val imm = vh.itemView.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(vh.etSelectedCount, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }
}
//Получить список при помощи определенного элемента(те)
//Если элемент списка это те то запустить новую фунцию и скрыть эту те
//Иначе обновить видимость элемента
/*
fun collapseItems(localViewModel: IncomeSessionViewModel, item: IncomeItem) {
    var list: MutableList<IncomeItem> = mutableListOf()
    localViewModel.items.value?.forEach { inner ->
        if(inner.isExpandable && item.name == inner.TE){
            val new = inner.copy(isExpanded = false)
            collapseItems(localViewModel, inner)
            list.add(new)
        }else if(item.name == inner.TE){
            list.add(inner.copy(isShown = false))
        }
    }
    localViewModel.updateItems(list)
}*/
