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


    // Защита от дублей сканера
    private var isProcessingScan = false
    private var isConfirmingCount = false
    private var lastProcessedBarcode = ""
    private var lastScanTimestamp = 0L
    private val SCAN_ACTION = "android.intent.action.SCANRESULT"
    private val BARCODE_EXTRA = "value"
    private var finishDialog: AlertDialog? = null
    private var isFinishDialogOpening = false
    private val barcodeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == SCAN_ACTION) {
                val barcode = intent.getStringExtra(BARCODE_EXTRA)?.trim()
                val now = System.currentTimeMillis()

                if (!barcode.isNullOrEmpty()) {
                    // Игнорируем дубликат от ТСД, если он пришел меньше чем через 400 мс
                    if (barcode == lastProcessedBarcode && (now - lastScanTimestamp) < 400L) {
                        return
                    }
                    lastProcessedBarcode = barcode
                    lastScanTimestamp = now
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
        localViewModel.activeElement.observe(viewLifecycleOwner) { element ->
            if (element == null) return@observe
            mainAdapter.updateData(element.pickerList)
            updateActiveElement(element)
            binding.etCount.setText(element.amount.toString())

            val selectedIndex = element.pickerList.indexOfFirst { it.isSelected }
            if (selectedIndex != -1) {
                binding.rwListMain.smoothScrollToPosition(selectedIndex)
            } else if (element.pickerList.isNotEmpty()) {
                binding.rwListMain.smoothScrollToPosition(element.pickerList.lastIndex)
            }
        }
        localViewModel.loadCollection(assemblyRepo,sessionId)
        viewModel.Barcode.observe(viewLifecycleOwner) { barcode ->
            if (!barcode.isNullOrEmpty() &&
                viewModel.uiState.value is UiState.AssemblySessionMenu &&
                !isProcessingScan
            ) {
                val curOperation = localViewModel.menuStatus.value
                if (curOperation != AssemblySessionMenuType.ScanningMode.ordinal) {
                    viewModel.setBarcode("")
                    return@observe
                }

                val currentActiveElement = localViewModel.activeElement.value ?: return@observe
                val activeElementList = currentActiveElement.pickerList
                isProcessingScan = true

                lifecycleScope.launch {
                    try {
                        var isCountMode = false
                        withContext(Dispatchers.IO) {
                            for (counter in 0 until activeElementList.count()) {
                                val currElement = activeElementList[counter]
                                if (currElement.isSelected && currElement.data.any { item -> item == barcode }) {
                                    if (counter == 0) {
                                        val pickerItem = assemblyRepo.getPickerItemById(currentActiveElement.assemblyItemId)
                                        val updatedItem = pickerItem.copy(
                                            startedAt = System.currentTimeMillis(),
                                            status = StatusType.Work.ordinal
                                        )
                                        localViewModel.updatePickerItemWithSync(assemblyRepo, sessionId, updatedItem, pickerItem)
                                        withContext(Dispatchers.Main) {
                                            pushChanges(requireActivity())
                                        }
                                    }
                                    if (counter + 1 == activeElementList.size) {
                                        isCountMode = true
                                        activeElementList.forEach { item -> item.isSelected = false }
                                    } else {
                                        activeElementList[counter].isSelected = false
                                        activeElementList[counter + 1].isSelected = true
                                        break
                                    }
                                }
                            }
                        }
                        withContext(Dispatchers.Main) {
                            if (isCountMode) {
                                localViewModel._menuStatus.value = AssemblySessionMenuType.CountMode.ordinal
                            } else {
                                viewModel.switchScanningMode()
                                viewModel.switchScanningMode()
                            }
                            localViewModel._activeElement.value?.let { t ->
                                t.pickerList = activeElementList
                                localViewModel._activeElement.value = t
                            }
                            viewModel.setBarcode("")
                        }
                    } finally {
                        isProcessingScan = false
                    }
                }
            }
        }
        viewModel.ConfirmAssemblyStep.observe(viewLifecycleOwner) { shouldConfirm ->
            if (shouldConfirm && !isProcessingScan) {
                val currentStatus = localViewModel.menuStatus.value
                if (currentStatus == AssemblySessionMenuType.ScanningMode.ordinal) {
                    val activeStep = localViewModel.activeElement.value?.pickerList?.firstOrNull { it.isSelected }
                    val validBarcode = activeStep?.data?.firstOrNull()

                    if (!validBarcode.isNullOrEmpty()) {
                        viewModel.setBarcode(validBarcode)
                    } else {
                        Toast.makeText(requireContext(), "Нет штрихкода для подтверждения", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        with(binding){
            swipe.setOnRefreshListener {
                startFullSync(requireContext())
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
        // 1. Защита: подтверждать количество можно ТОЛЬКО в режиме CountMode и не чаще 1 раза за шаг
        if (isConfirmingCount || localViewModel.menuStatus.value != AssemblySessionMenuType.CountMode.ordinal) {
            return
        }
        val currentElement = localViewModel.activeElement.value ?: return
        val enteredAmount = text.trim().toIntOrNull() ?: return

        isConfirmingCount = true

        if (currentElement.amount == enteredAmount) {
            lifecycleScope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val curItem = assemblyRepo.getPickerItemById(currentElement.assemblyItemId)
                        val updatedItem = curItem.copy(
                            finishedAt = System.currentTimeMillis(),
                            status = StatusType.Finished.ordinal
                        )
                        localViewModel.updatePickerItemWithSync(assemblyRepo, sessionId, updatedItem, curItem)
                    }
                    pushChanges(requireActivity())

                    withContext(Dispatchers.Main) {
                        localViewModel.appendResultItem(
                            currentElement.copy(amount = enteredAmount)
                        )

                        val remainingItems = localViewModel._items.value.orEmpty().drop(1)
                        localViewModel._items.value = remainingItems

                        if (remainingItems.isNotEmpty()) {
                            localViewModel._menuStatus.value = AssemblySessionMenuType.ScanningMode.ordinal
                            localViewModel._activeElement.value = remainingItems.first()
                        } else {
                            localViewModel._menuStatus.value = AssemblySessionMenuType.OutMode.ordinal
                        }
                    }
                } finally {
                    isConfirmingCount = false
                }
            }
        } else {
            val notificationView = LayoutInflater.from(requireActivity())
                .inflate(R.layout.dialog, null)

            val tv = notificationView.findViewById<TextView>(R.id.etDialog)
            val btnYess = notificationView.findViewById<Button>(R.id.btnYes)
            val btnCancell = notificationView.findViewById<Button>(R.id.btnNo)

            val notificationDialog = AlertDialog.Builder(requireActivity())
                .setView(notificationView)
                .create()

            tv.text = "Количество товара не соответствует заявленому. Продолжить?"
            btnYess.setOnClickListener {
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        val curItem = assemblyRepo.getPickerItemById(currentElement.assemblyItemId)
                        val updatedItem = curItem.copy(
                            finishedAt = System.currentTimeMillis(),
                            status = StatusType.Finished.ordinal
                        )
                        localViewModel.updatePickerItemWithSync(assemblyRepo, sessionId, updatedItem, curItem)
                    }
                    pushChanges(requireActivity())

                    withContext(Dispatchers.Main) {
                        localViewModel.appendResultItem(
                            currentElement.copy(amount = enteredAmount)
                        )

                        val remainingItems = localViewModel._items.value.orEmpty().drop(1)
                        localViewModel._items.value = remainingItems

                        if (remainingItems.isNotEmpty()) {
                            localViewModel._menuStatus.value = AssemblySessionMenuType.ScanningMode.ordinal
                            localViewModel._activeElement.value = remainingItems.first()
                        } else {
                            localViewModel._menuStatus.value = AssemblySessionMenuType.OutMode.ordinal
                        }
                    }
                }
                notificationDialog.dismiss()
            }
            btnCancell.setOnClickListener {
                notificationDialog.dismiss()
                binding.etCount.requestFocus()
                binding.etCount.post {
                    binding.etCount.setTextColor(Color.WHITE)
                    binding.etCount.selectAll()
                }
            }
            notificationDialog.setOnDismissListener {
                isConfirmingCount = false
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
        if (isFinishDialogOpening || finishDialog?.isShowing == true) return
        isFinishDialogOpening = true

        lifecycleScope.launch {
            try {
                val (prefilledCell, availableCells) = localViewModel.getOutDialogData(assemblyRepo, sessionId)

                val dialogView = LayoutInflater.from(requireActivity())
                    .inflate(R.layout.dialog_with_et, null)

                val et = dialogView.findViewById<EditText>(R.id.etDialog)
                val btnYes = dialogView.findViewById<Button>(R.id.btnYes)
                val btnCancel = dialogView.findViewById<Button>(R.id.btnCancel)

                if (!prefilledCell.isNullOrEmpty()) {
                    et.setText(prefilledCell)
                    et.setSelection(prefilledCell.length)
                }

                // Используйте только один способ выбора (например, AutoCompleteTextView или отдельную кнопку),
                // чтобы клик по EditText для ввода со сканера не открывал второй AlertDialog поверх первого.

                val dialog = AlertDialog.Builder(requireActivity())
                    .setView(dialogView)
                    .create()

                finishDialog = dialog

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
                dialog.setOnDismissListener {
                    finishDialog = null
                    isFinishDialogOpening = false
                }

                dialog.show()
            } catch (e: Exception) {
                isFinishDialogOpening = false
                e.printStackTrace()
            }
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
