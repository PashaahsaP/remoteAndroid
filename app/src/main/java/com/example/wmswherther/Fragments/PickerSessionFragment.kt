package com.example.wmswherther.Fragments

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent.ACTION_DOWN
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.example.wmsRemote.Adapters.AssemblySessionAdapter
import com.example.wmsRemote.Adapters.AssemblySessionMainAdapter
import com.example.wmsRemote.MainActivity
import com.example.wmsRemote.R
import com.example.wmsRemote.data.db.MainDB
import com.example.wmsRemote.data.enums.AssemblySessionMenuType
import com.example.wmsRemote.data.enums.StatusType
import com.example.wmsRemote.databinding.ActivityAssemblyBinding
import com.example.wmsRemote.isBoxTE
import com.example.wmsRemote.viewModel.AssemblySessionViewModel
import com.example.wmswherther.Classes.AssemblyItem
import com.example.wmswherther.Classes.IncomeItem
import com.example.wmswherther.Classes.UiState
import com.example.wmswherther.Classes.UiState.IncomeSessionMenu
import com.example.wmswherther.data.db.Repositories.AssemblyRepository
import com.example.wmswherther.data.db.SyncWorker
import com.example.wmswherther.viewModel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PickerSessionFragment: Fragment() {
    private val SCAN_ACTION = "android.intent.action.SCANRESULT"
    private val BARCODE_EXTRA = "value"
    private val barcodeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == SCAN_ACTION) {
                // Извлекаем строку штрихкода
                val barcode = intent.getStringExtra(BARCODE_EXTRA)

                if (!barcode.isNullOrEmpty()) {
                    // УРА! Данные у нас в коде напрямую
                    viewModel.setBarcode(barcode)
                }
            }
        }
    }
    private var _binding: ActivityAssemblyBinding? = null
    private lateinit var localViewModel: AssemblySessionViewModel
    private val binding
        get() = _binding ?: throw IllegalStateException("Binding for AssemblyMain")
    private val viewModel: MainViewModel by activityViewModels()
    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(SCAN_ACTION)

        // Регистрируем через контекст Активити
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            requireActivity().registerReceiver(barcodeReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            requireActivity().registerReceiver(barcodeReceiver, filter)
        }
    }
    override fun onPause() {
        super.onPause()
        try {
            requireActivity().unregisterReceiver(barcodeReceiver)
        } catch (e: IllegalArgumentException) {
            // На случай, если ресивер не был зарегистрирован
            e.printStackTrace()
        }
    }
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {


        val db = MainDB.getDB(requireActivity())
        _binding = ActivityAssemblyBinding.inflate(layoutInflater)
        localViewModel = ViewModelProvider(this).get(AssemblySessionViewModel::class.java)
        localViewModel._menuStatus.value = AssemblySessionMenuType.ScanningMode.ordinal
        var adapter = AssemblySessionAdapter(requireActivity(), lifecycleScope, localViewModel, listOf())
        var mainAdapter = AssemblySessionMainAdapter(requireActivity(), lifecycleScope, localViewModel, listOf())
        var recyclerView: RecyclerView = binding.rwListItem
        recyclerView.layoutManager = LinearLayoutManager(requireActivity())
        recyclerView.adapter = adapter

        var recyclerViewMain: RecyclerView = binding.rwListMain
        recyclerViewMain.layoutManager = LinearLayoutManager(requireActivity())
        recyclerViewMain.adapter = mainAdapter
        var sessionId = (viewModel.uiState.value as UiState.AssemblySessionMenu).sessionId

        val assemblyRepo = ServiceLocator.assemblyRepository ?: AssemblyRepository(db.getDao())

        viewModel.IsFinishedAssemblySession.observe(viewLifecycleOwner, { status ->
            if(status){
                showFinishDialog(assemblyRepo, sessionId)
            }
        })
        localViewModel.items.observe(viewLifecycleOwner, { items ->
            lifecycleScope.launch {
                withContext(Dispatchers.Main){
                    adapter.updateData(items)
                }
            }
        })
        localViewModel.assemblyStatus.observe(viewLifecycleOwner, { status ->
            lifecycleScope.launch {
                withContext(Dispatchers.Main){
                    updateAssemblyStyle(status)
                }
            }
        })
        localViewModel.menuStatus.observe(viewLifecycleOwner, { status ->
            lifecycleScope.launch {
                withContext(Dispatchers.Main){
                    if(status == AssemblySessionMenuType.CountMode.ordinal){
                        binding.etCount.isEnabled = true
                        binding.etCount.requestFocus()
                        binding.etCount.post {
                            binding.etCount.setTextColor(Color.WHITE)
                            binding.etCount.selectAll()
                        }
                        viewModel.switchScanningMode()
                    }else if (status == AssemblySessionMenuType.ScanningMode.ordinal){
                        binding.etCount.setTextColor(ContextCompat.getColor(requireActivity(), R.color.regularGrey))
                        binding.etCount.isEnabled = false
                        viewModel.switchScanningMode()
                    }else{
                        binding.etCount.setText("")
                        binding.rwListMain.visibility = View.GONE
                        binding.etCount.visibility = View.GONE

                        showFinishDialog(assemblyRepo, sessionId)


                    }
                }
            }
        })
        localViewModel.activeElement.observe(viewLifecycleOwner, { element->
            localViewModel.activeElement.observe(viewLifecycleOwner) { element ->
                mainAdapter.updateData(element.pickerList)
                updateActiveElement(element)
                binding.etCount.setText(element.amount.toString())

                // Находим индекс текущего активного шага и скроллим к нему
                val selectedIndex = element.pickerList.indexOfFirst { it.isSelected }
                if (selectedIndex != -1) {
                    binding.rwListMain.smoothScrollToPosition(selectedIndex)
                } else if (element.pickerList.isNotEmpty()) {
                    // Если всё отсканировано (режим ввода количества), скроллим к последнему элементу (товару)
                    binding.rwListMain.smoothScrollToPosition(element.pickerList.lastIndex)
                }
            }
        })
        localViewModel.loadCollection(assemblyRepo,sessionId)
        viewModel.Barcode.observe(viewLifecycleOwner, { barcode ->
            if(barcode != "" && viewModel.uiState.value is UiState.AssemblySessionMenu) {
                lifecycleScope.launch {
                    var isCountMode : Boolean = false
                    var activeElementList = localViewModel.activeElement.value!!.pickerList
                    withContext(Dispatchers.IO) {
                        var curOperation = localViewModel.menuStatus.value
                        if(curOperation == AssemblySessionMenuType.ScanningMode.ordinal){
                            // Найти активный элемент в списке
                            for (counter in 0 .. activeElementList.count() - 1){
                                // Получение текущего элемента
                                var currElement = activeElementList[counter]
                                if(currElement.isSelected && currElement.data.any{item -> item == barcode}){
                                    //обновить время начала сборки элемента
                                    if(counter == 0){
                                        val pickerItem = assemblyRepo.getPickerItemById(localViewModel.activeElement.value!!.assemblyItemId)
                                        val updatedItem = pickerItem.copy(
                                            startedAt = System.currentTimeMillis(),
                                            status = StatusType.Work.ordinal
                                        )
                                        localViewModel.updatePickerItemWithSync(assemblyRepo, sessionId, updatedItem, pickerItem)
                                        withContext(Dispatchers.Main) {
                                            pushChanges(requireActivity()) // Отправляем статус "В работе" на сервер
                                        }
                                    }
                                    // Если это последний элемент то надо переключить режим на ввод количества
                                    // Обновить адаптер текущего элемента
                                    if(counter + 1  == activeElementList.size){
                                        isCountMode = true
                                        activeElementList.map { item -> item.isSelected = false }

                                    }
                                    // Иначе сделать следующий элемент в списке выбранным
                                    // Обновить адаптер текущего элемента
                                    else{
                                        activeElementList[counter].isSelected = false
                                        activeElementList[counter + 1].isSelected = true
                                        break
                                    }

                                }
                            }
                        }
                    }
                    withContext(Dispatchers.Main){
                        if(isCountMode){
                            localViewModel._menuStatus.value = AssemblySessionMenuType.CountMode.ordinal
                        }else{
                            viewModel.switchScanningMode()
                            viewModel.switchScanningMode()
                        }
                        var t = localViewModel._activeElement.value
                        t!!.pickerList = activeElementList
                        localViewModel._activeElement.value = t

                    }
                }
            }
        })
        viewModel.ConfirmAssemblyStep.observe(viewLifecycleOwner) { shouldConfirm ->
            if (shouldConfirm) {
                val currentStatus = localViewModel.menuStatus.value
                if (currentStatus == AssemblySessionMenuType.ScanningMode.ordinal) {
                    val activeStep = localViewModel.activeElement.value?.pickerList?.firstOrNull { it.isSelected }
                    val validBarcode = activeStep?.data?.firstOrNull()

                    if (!validBarcode.isNullOrEmpty()) {
                        viewModel.setBarcode(validBarcode)
                        viewModel.setBarcode("") // сбрасываем, как это делается после сканирования в MainActivity
                    } else {
                        Toast.makeText(requireContext(), "Нет штрихкода для подтверждения", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        with(binding){
            swipe.setOnRefreshListener {
                pullChanges(requireActivity())
                swipe.isRefreshing = false

            }
            etCount.setOnEditorActionListener { v, actionId, event ->
                val text = binding.etCount.text.toString()
                val isDoneAction = actionId == EditorInfo.IME_ACTION_DONE ||
                        actionId == EditorInfo.IME_ACTION_NEXT ||
                        actionId == EditorInfo.IME_NULL
                val isEnterKey = event != null &&
                        (event.keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                                event.keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER) &&
                        event.action == android.view.KeyEvent.ACTION_DOWN

                if (isDoneAction || isEnterKey) {
                    handleCountConfirm(
                        text,
                        assemblyRepo,
                        sessionId
                    ) // вынесите сюда вашу логику подтверждения количества
                    return@setOnEditorActionListener true
                }
                false
            }
        }
        return  binding.root
    }

    private fun handleCountConfirm(
        text: String,
        assemblyRepo: AssemblyRepository,
        sessionId: String
    ) {
        if (text != "") {
            if (localViewModel.activeElement.value!!.amount == text.toInt()) {
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        val curItem = assemblyRepo.getPickerItemById(localViewModel.activeElement.value!!.assemblyItemId)
                        val updatedItem = curItem.copy(
                            finishedAt = System.currentTimeMillis(),
                            status = StatusType.Finished.ordinal
                        )
                        localViewModel.updatePickerItemWithSync(assemblyRepo, sessionId, updatedItem, curItem)
                    }
                    pushChanges(requireActivity())


                    // Иначе надо сменить элемент
                    withContext(Dispatchers.Main) {
                        localViewModel.appendResultItem(
                            localViewModel._items.value!!.last().copy(amount = text.toInt())
                        )
                        localViewModel._items.value = localViewModel._items.value!!.drop(1)
                        if (localViewModel._items.value!!.count() != 0) {
                            var coll: AssemblyItem = localViewModel._items.value!!.first()
                            localViewModel._activeElement.value = coll
                            localViewModel._menuStatus.value =
                                AssemblySessionMenuType.ScanningMode.ordinal
                        } else {
                            localViewModel._menuStatus.value =
                                AssemblySessionMenuType.OutMode.ordinal

                        }

                    }
                }


            } else {
                // Если количество меньше или больше заявленного то спросить уверен ли что норм все и при нажатии нет надо вернуть фокус
                val notificationView = LayoutInflater.from(requireActivity())
                    .inflate(R.layout.dialog, null)

                val tv = notificationView.findViewById<TextView>(R.id.etDialog)
                val btnYess = notificationView.findViewById<Button>(R.id.btnYes)
                val btnCancell = notificationView.findViewById<Button>(R.id.btnNo)

                var notificationDialog = AlertDialog.Builder(requireActivity())
                    .setView(notificationView)
                    .create()

                tv.setText("Количество товара не соответствует заявленому. Продолжить?")
                btnYess.setOnClickListener {

                    localViewModel.appendResultItem(
                        localViewModel._items.value!!.last().copy(amount = text.toInt())
                    )
                    localViewModel._items.value = localViewModel._items.value!!.drop(1)
                    // Обновить текущий элемент
                    var coll: AssemblyItem = localViewModel._items.value!!.first()
                    localViewModel._activeElement.value = coll
                    // Сменить фокус
                    localViewModel._menuStatus.value = AssemblySessionMenuType.ScanningMode.ordinal
                    notificationDialog.dismiss()

                }
                btnCancell.setOnClickListener {
                    binding.etCount.requestFocus()
                    binding.etCount.post {
                        binding.etCount.setTextColor(Color.WHITE)
                        binding.etCount.selectAll()
                    }
                }

                notificationDialog.show()


            }

            binding.etCount.setTextColor(
                ContextCompat.getColor(
                    requireActivity(),
                    R.color.regularGrey
                )
            )
        }
    }

    /* private suspend fun prepareItem(
         db: MainDB,
         activeElement: AssemblyItem?
     ) {
         lifecycleScope.launch {
             withContext(Dispatchers.IO){
                 var goods = db.getDao().getGoodsById(activeElement!!.goodsId)
                 var sessionItem = db.getDao().getPickerItemById(activeElement.assemblyItemId)
             }
         }

     }*/

    private fun updateAssemblyStyle(status: Int?) {
       /* with(binding){
            if(StatusType.EnterCell.ordinal == status){
                tvCell.setTextColor(resources.getColor(R.color.white))
                tvGoodsName.setTextColor(resources.getColor(R.color.regularGrey))
                tvBarcode.setTextColor(resources.getColor(R.color.regularGrey))
                etCount.setTextColor(resources.getColor(R.color.regularGrey))
                etInput.isEnabled = true
                etInput.requestFocus()
                etCount.isEnabled = false
            }else if(StatusType.EnterBarcode.ordinal == status){
                tvGoodsName.setTextColor(resources.getColor(R.color.white))
                tvBarcode.setTextColor(resources.getColor(R.color.white ))
                tvCell.setTextColor(resources.getColor(R.color.regularGrey))
            }else{
                tvGoodsName.setTextColor(resources.getColor(R.color.regularGrey))
                tvBarcode.setTextColor(resources.getColor(R.color.regularGrey))
                etCount.setTextColor(resources.getColor(R.color.white))
                etCount.isEnabled = true
                etInput.isEnabled = false
                etCount.requestFocus()
            }
        }*/
    }
    private fun updateMenuStyle(status: Int?) {
        if(status == 0){
            binding.llMenuContainer.visibility = View.VISIBLE
            binding.llAssemblyContainer.visibility = View.GONE
        }
        else if(status == 1){
            binding.llMenuContainer.visibility = View.GONE
            binding.llAssemblyContainer.visibility = View.VISIBLE
        }
    }
    private fun updateActiveElement(newItem: AssemblyItem) {
       /* with(binding){
            tvCell.text = newItem!!.cell
            //tvBarcode.text = "456546546"
            tvGoodsName.text = newItem.name
            etCount.setText(newItem.amount.toString())
        }*/
    }

    private fun showFinishDialog(assemblyRepo: AssemblyRepository, sessionId: String) {
        lifecycleScope.launch {
            val (prefilledCell, availableCells) = localViewModel.getOutDialogData(assemblyRepo, sessionId)

            val dialogView = LayoutInflater.from(requireActivity())
                .inflate(R.layout.dialog_with_et, null)

            val et = dialogView.findViewById<EditText>(R.id.etDialog)
            val btnYes = dialogView.findViewById<Button>(R.id.btnYes)
            val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)

            // Если в сессии уже была указана ячейка — подставляем её
            if (!prefilledCell.isNullOrEmpty()) {
                et.setText(prefilledCell)
                et.setSelection(prefilledCell.length)
            }

            // Если в layout заменить EditText на AutoCompleteTextView (или добавить Spinner/кнопку выбора):
            if (et is android.widget.AutoCompleteTextView) {
                val adapter = android.widget.ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_dropdown_item_1line,
                    availableCells
                )
                et.setAdapter(adapter)
                et.threshold = 0 // Показывать список сразу при клике
                et.setOnClickListener { et.showDropDown() }
            } else if (availableCells.isNotEmpty()) {
                // Если менять XML сейчас неудобно — показываем список по клику на само поле
                et.setOnClickListener {
                    AlertDialog.Builder(requireContext())
                        .setTitle("Выберите ячейку отгрузки")
                        .setItems(availableCells.toTypedArray()) { _, which ->
                            et.setText(availableCells[which])
                        }
                        .show()
                }
            }

            val dialog = AlertDialog.Builder(requireActivity())
                .setView(dialogView)
                .create()

            btnYes.setOnClickListener {
                val text = et.text.toString().trim()
                lifecycleScope.launch {
                    if (localViewModel.isOutCellType(assemblyRepo, text)) {
                        localViewModel.finishSession(assemblyRepo, text, sessionId, viewModel)
                        pushChanges(requireActivity())
                        dialog.dismiss()
                    } else {
                        Toast.makeText(requireContext(), "Неверный формат ячейки (ожидается OUT**)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            btnCancel.setOnClickListener {
                dialog.dismiss()
            }
            dialog.show()
        }
    }
}
private fun pushChanges(requireActivity: FragmentActivity) {
    val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
    val data = Data.Builder()
        .putString("sync_type", "PUSH")
        .build()

    val request =
        OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setInputData(data)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()

    WorkManager.getInstance(requireActivity)
        .enqueue(request)
}
private fun pullChanges(requireActivity: FragmentActivity) {
    val data = Data.Builder()
        .putString("sync_type", "FULL")
        .build()

    val request =
        OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(data)
            .build()

    WorkManager.getInstance(requireActivity)
        .enqueue(request)
}
