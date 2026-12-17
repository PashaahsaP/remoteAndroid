package com.example.wmswherther.Fragments

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.example.wmsRemote.Adapters.MoveSessionAdapter
import com.example.wmsRemote.R
import com.example.wmsRemote.data.db.MainDB
import com.example.wmsRemote.data.enums.OperationType
import com.example.wmsRemote.databinding.FragmentMoveSessionBinding
import com.example.wmsRemote.viewModel.MoveSessionViewModel
import com.example.wmswherther.Classes.UiState
import com.example.wmswherther.Classes.UiState.IncomeSessionMenu
import com.example.wmswherther.data.db.Entityes.CellType
import com.example.wmswherther.data.db.Repositories.IncomeRepository
import com.example.wmswherther.data.db.Repositories.MoveRepository
import com.example.wmswherther.data.db.Repositories.MoveeRepository
import com.example.wmswherther.data.db.SyncWorker
import com.example.wmswherther.data.factory.CellFactory
import com.example.wmswherther.data.factory.ChangeFactory
import com.example.wmswherther.viewModel.MainViewModel
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MoveSessionFragment: Fragment() {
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
    private var _binding: FragmentMoveSessionBinding? = null
    private val binding
        get() = _binding ?: throw IllegalStateException("Binding for FragmentIncome")
    private val viewModel: MainViewModel by activityViewModels()


    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val localViewModel = ViewModelProvider(requireActivity()).get(MoveSessionViewModel::class)
        _binding = FragmentMoveSessionBinding.inflate(inflater)
        var listTypes : List<CellType> = listOf()
        val dao = MainDB.getDB(requireActivity()).getDao()
        var moveRepo: MoveeRepository = ServiceLocator.moveRepository ?: MoveeRepository(dao)

        var recyclerView: RecyclerView = binding.rwContainer
        var adapter = MoveSessionAdapter(listOf(), requireActivity(), localViewModel, recyclerView)
        recyclerView.layoutManager = LinearLayoutManager(requireActivity())
        recyclerView.adapter = adapter
        localViewModel.setSelectionForAll(viewModel.IsSelectedMoveList.value ?: false)

        localViewModel.viewModelScope.launch {
            withContext(Dispatchers.IO) {
                listTypes = moveRepo.getCellTypes()
            }
        }
       /* localViewModel.counter.observe(requireActivity(), { count ->
            if(viewModel.uiState.value is UiState.MoveSessionMenu) {
                val ui = viewModel.uiState.value as UiState.MoveSessionMenu
                if (count == 0) {
                    viewModel.setActiveUi(ui.copy(isEmptyList = true))
                } else {
                    viewModel.setActiveUi(ui.copy(isEmptyList = false))
                }
            }
        })*/
        viewModel.Barcode.observe(viewLifecycleOwner, { barcode ->
            //TODO сделать чтобы была сортировка по те, количеству и прочему перед добавлением
            //TODO  Если нажал ТЕ надо сделать чтобы можно было отменить добавление товара в те.
            if(barcode != "" && viewModel.uiState.value is UiState.MoveSessionMenu && viewModel.IsMovingTe.value == false) {
                if (isCell(barcode, listTypes)) {
                    if (localViewModel.isMoving.value != null && localViewModel.isMoving.value!! && !barcode.contains("IN")) { //режим перемещения активирован, надо переместить товар
                        localViewModel.moveItems(barcode, moveRepo, viewModel)//TODO сделать перемещение те
                        pushChanges(requireActivity())
                        viewModel.setActiveUi((viewModel.uiState.value as UiState.MoveSessionMenu).copy(isPinned = false))
                        // если числа равны то смена ячейки
                        // иначе создается новый goods
                    } else {
                        if(viewModel.uiState.value is UiState.MoveSessionMenu && (viewModel.uiState.value as UiState.MoveSessionMenu).isPinned == false) {
                            //TODO добавить проверку режима pinned cell
                            val totalCount = localViewModel.myData.value!!.toList().sumOf { it.haveCount }
                            if (totalCount != 0){
                                val dialog = AlertDialog.Builder(requireActivity())
                                    .setTitle("Выход")
                                    .setMessage("Есть остканированный товар, при переходе в другую ячейку прогресс сбросится!")
                                    .setPositiveButton("Да") { _, _ ->
                                        localViewModel.updateCell(barcode)
                                        localViewModel.loadData(moveRepo, barcode, viewModel)
                                        localViewModel.setCounter(0)
                                    }
                                    .setNegativeButton("Нет", null)
                                    .create()
                                dialog.show()
                            }else {
                                localViewModel.updateCell(barcode)
                                localViewModel.loadData(moveRepo, barcode, viewModel)
                            }
                        }else{
                            localViewModel.changeList(barcode, moveRepo, listTypes)
                        }
                    }
                } else {
                    if(barcode != null)
                        localViewModel.changeList(barcode, moveRepo, listTypes)
                    //TODO шк тут надо, НАЙТИ в бд и ...
                }
            }
        })
        viewModel.IsSelectedMoveList.observe(viewLifecycleOwner, { state ->
            localViewModel.setSelection(state)
        })
        localViewModel.isMoving.observe(requireActivity(), {isMove->
            if (isMove) {
                binding.btnMove.visibility = View.GONE
                binding.btnCancel.visibility = View.VISIBLE
            }else {
                binding.btnMove.visibility = View.VISIBLE
                binding.btnCancel.visibility = View.GONE
            }
        })
        localViewModel.cell.observe(requireActivity(), {str ->
            if (str != ""){
                binding.btnMove.visibility = View.VISIBLE
            }else{
                binding.btnMove.visibility = View.GONE
            }
            binding.tvCellName.text = str
        })
        localViewModel.myData.observe(requireActivity(), {data ->
            adapter.updateData(data, localViewModel.getSelectedItem())
        })
        viewModel.IsMovingTe.observe(viewLifecycleOwner , { IsMoving ->
            if (!IsMoving) return@observe
            if (IsMoving == true && (localViewModel.cell.value != "" && localViewModel.cell.value != null)) {
                val view = LayoutInflater.from(requireContext())
                    .inflate(R.layout.dialog_with_et, null)

                val et = view.findViewById<EditText>(R.id.etDialog)
                val btnYes = view.findViewById<Button>(R.id.btnYes)
                val btnCancel = view.findViewById<Button>(R.id.btnCancel)

                val dialog = AlertDialog.Builder(requireContext())
                    .setView(view)
                    .create()

                val barcodeObserver = Observer<String> { barcode ->
                    if (dialog.isShowing) {
                        et.setText(barcode)
                    }
                }

                btnYes.setOnClickListener {
                    // Используем viewLifecycleOwner.lifecycleScope
                    viewLifecycleOwner.lifecycleScope.launch {
                        val cellName = localViewModel.cell.value ?: ""
                        val destinationName = et.text.toString()
                        val cellTypes = moveRepo.getCellTypes()

                        if (isTE(cellName, moveRepo) && isCell(destinationName, cellTypes)) {
                            val teCell = moveRepo.getCellByName(cellName)
                            var destinationCell = moveRepo.getCellByName(destinationName)

                            // Если ячейка назначения не найдена в БД, создаём её
                            if (destinationCell == null) {
                                // Находим подходящий тип ячейки по маске, чтобы получить typeCellId
                                val matchedType = cellTypes.firstOrNull { cellType ->
                                    val mask = cellType.mask ?: return@firstOrNull false
                                    mask.length == destinationName.length &&
                                            mask.indices.all { i ->
                                                when (mask[i]) {
                                                    '#' -> destinationName[i].isDigit()
                                                    '*' -> destinationName[i].isLetter()
                                                    else -> mask[i] == destinationName[i]
                                                }
                                            }
                                }

                                if (matchedType != null) {
                                    val newCell = CellFactory.create(
                                        typeCellId = matchedType.id,
                                        parentCellId = null,
                                        name = destinationName
                                    )
                                    // Укажите актуальный OperationType для создания ячейки (например, InsertCell или CreateCell)
                                    val insertChange = ChangeFactory.create(
                                        "",
                                        Gson().toJson(newCell),
                                        newCell.id,
                                        0,
                                        OperationType.InsertCell
                                    )
                                    destinationCell = dao.insertCellSync(newCell, insertChange)
                                }
                            }

                            // Обновляем ТЕ, привязывая к существующей или только что созданной ячейке
                            if (teCell != null && destinationCell != null) {
                                val updatedTe = teCell.copy(parentCellId = destinationCell.id)
                                val changeCell = ChangeFactory.create(
                                    Gson().toJson(teCell),
                                    Gson().toJson(updatedTe),
                                    updatedTe.id,
                                    1,
                                    OperationType.UpdateCell
                                )
                                dao.updateCellAsync(updatedTe, changeCell)
                                pushChanges(requireActivity())
                            } else {
                                Toast.makeText(requireContext(), "Cell not found or failed to create", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(requireContext(), "smt wrong", Toast.LENGTH_SHORT).show()
                        }
                        dialog.dismiss()
                    }
                }

                btnCancel.setOnClickListener {
                    dialog.dismiss()
                }

                dialog.setOnDismissListener {
                    viewModel.Barcode.removeObserver(barcodeObserver)
                    viewModel.UnMoveTe()
                }
                dialog.show()
                viewModel.Barcode.observe(viewLifecycleOwner, barcodeObserver)


            }else{
                viewModel.UnMoveTe()
            }
        })

        with(binding){
            //TODO make that cell displayed in top, move btn collapsed, cancel btn appear, changing flag moving
            btnMove.setOnClickListener{
                localViewModel.updateIsMoving(true)
            }
            btnCancel.setOnClickListener {
                localViewModel.updateIsMoving(false)
            }
            swipe.setOnRefreshListener {
                pullChanges(requireActivity())
                swipe.isRefreshing = false
            }
        }

        return binding.root
    }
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

    private suspend fun isTE(cell: String, moveRepo: MoveeRepository): Boolean {
        val cells = moveRepo.getCellTypes().filter { cellType -> cellType.type == "te" }

        return cells.any { cellType ->
            val mask = cellType.mask ?: return@any false

            mask.length == cell.length &&
                    mask.indices.all { i ->
                        when (mask[i]) {
                            '#' -> cell[i].isDigit()
                            else -> mask[i] == cell[i]
                        }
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

fun isCell(cell: String, cells: List<CellType>): Boolean {

    return cells.any { cellType ->
        val mask = cellType.mask ?: return@any false

        mask.length == cell.length &&
                mask.indices.all { i ->
                    when (mask[i]) {
                        '#' -> cell[i].isDigit()
                        '*' -> cell[i].isLetter()
                        else -> mask[i] == cell[i]
                    }
                }
    }
    return  false
}

fun convertToInt(nullableInt: Int?): Int {
    return nullableInt ?: 0  // If nullableInt is null, use 0 as default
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