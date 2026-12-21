package com.example.wmswherther.Fragments

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.wmsRemote.data.db.Dao
import com.example.wmsRemote.data.db.MainDB
import com.example.wmsRemote.databinding.FragmentIncomeSessionBinding
import com.example.wmswherther.Adapters.IncomeSessionAdapter
import com.example.wmswherther.Adapters.OutcomeSessionAdapter
import com.example.wmswherther.Classes.IncomeItem
import com.example.wmswherther.Classes.UiState
import com.example.wmswherther.viewModel.MainViewModel
import com.example.wmswherther.viewModel.OutcomeSessionViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OutcomeSessionFragment : Fragment() {

    private val SCAN_ACTION = "android.intent.action.SCANRESULT"
    private val BARCODE_EXTRA = "value"
    private var _binding: FragmentIncomeSessionBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels()
    private lateinit var localViewModel: OutcomeSessionViewModel

    private val barcodeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == SCAN_ACTION) {
                val barcode = intent.getStringExtra(BARCODE_EXTRA)?.trim()
                if (!barcode.isNullOrEmpty()) {
                    viewModel.setBarcode(barcode)
                }
            }
        }
    }





    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentIncomeSessionBinding.inflate(inflater, container, false)
        localViewModel = ViewModelProvider(this)[OutcomeSessionViewModel::class.java]
        val dao = MainDB.getDB(requireActivity()).getDao()
        val sessionId = arguments?.getString("id")

        // Примечание: если в IncomeSessionAdapter передается IncomeSessionViewModel,
        // создайте OutcomeSessionAdapter по его аналогии с заменой типа ViewModel
        val adapter = OutcomeSessionAdapter(
            mutableListOf(),
            binding.rwIncomeSessionList,
            localViewModel,
            requireActivity(),
            viewModel
        )
        binding.rwIncomeSessionList.layoutManager = LinearLayoutManager(requireActivity())
        binding.rwIncomeSessionList.adapter = adapter

        localViewModel.items.observe(viewLifecycleOwner) { items ->
            adapter.updateCollection(items, 0)
        }
        localViewModel.CurrentCountOfCount.observe(viewLifecycleOwner) { count ->
            binding.tvLineCounter.text = "$count  /"
        }
        localViewModel.CountOfCount.observe(viewLifecycleOwner) { total ->
            binding.tvCounterCounter.text = total.toString()
        }
        localViewModel.currentCellName.observe(viewLifecycleOwner) { name ->
            binding.tvCellName.text = name
        }
        localViewModel.IsFinish.observe(viewLifecycleOwner) { isReady ->
            binding.btnFinish.visibility = if (isReady) View.VISIBLE else View.GONE
        }

        viewModel.Barcode.observe(viewLifecycleOwner) { barcode ->
            if (!barcode.isNullOrEmpty() && viewModel.uiState.value is UiState.OutcomeSessionMenu) {
                handleScan(barcode, dao)
                viewModel.setBarcode("")
            }
        }

        binding.btnFinish.setOnClickListener {
            finishAndExit(dao, sessionId.toString())
        }

        binding.swipe.setOnRefreshListener {
            startFullSync(requireContext())
            binding.swipe.isRefreshing = false
        }

        initSession(dao, sessionId.toString())
        return binding.root
    }

    private fun initSession(dao: Dao, sessionId: String) {
        lifecycleScope.launch {
            val (cellName, items) = withContext(Dispatchers.IO) {
                val session = dao.getOutcomeSessionById(sessionId)
                val outCell = dao.getCellById(session?.outCellId.orEmpty())
                val loaded = localViewModel.loadItems(dao, sessionId, outCell)
                outCell.name to loaded
            }
            localViewModel.setCellName(cellName)
            localViewModel.updateItems(items)
        }
    }

    private fun handleScan(barcode: String, dao: Dao) {
        lifecycleScope.launch {
            val currentList = localViewModel.items.value.orEmpty().toMutableList()
            var isMatched = false

            withContext(Dispatchers.IO) {
                val isTeBarcode = dao.getCellTypes()
                    .filter { it.type.equals("te", ignoreCase = true) }
                    .any { ct ->
                        val mask = ct.mask ?: return@any false
                        mask.length == barcode.length && mask.indices.all { i ->
                            when (mask[i]) {
                                '#' -> barcode[i].isDigit()
                                '*' -> barcode[i].isLetter()
                                else -> mask[i] == barcode[i]
                            }
                        }
                    }

                if (isTeBarcode) {
                    // Сканирование целой ТЕ (бокса): закрываем саму ТЕ и все товары внутри неё
                    val hasTe = currentList.any { it is IncomeItem.TEItem && it.teName == barcode }
                    if (hasTe) {
                        isMatched = true
                        currentList.forEach { item ->
                            if (item is IncomeItem.TEItem && item.teName == barcode) {
                                item.haveCount = 1
                            } else if (item is IncomeItem.GoodsItem && item.parentCellName == barcode) {
                                item.haveCount = item.allCount
                            }
                        }
                    }
                } else {
                    // Сканирование штрихкода товара: ищем позицию в отгрузке, где еще не набрано нужное кол-во
                    val bar = dao.getBarcodeByName(barcode)
                    if (bar != null) {
                        val targetItem = currentList.filterIsInstance<IncomeItem.GoodsItem>()
                            .firstOrNull { it.catalogId == bar.catalogId && it.haveCount < it.allCount }
                        if (targetItem != null) {
                            targetItem.haveCount += 1
                            isMatched = true
                        }
                    }
                }
            }

            if (isMatched) {
                localViewModel.updateItems(currentList)
            } else {
                Toast.makeText(requireContext(), "Позиция не найдена в отгрузке или уже набрана", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun finishAndExit(dao: Dao, sessionId: String) {
        lifecycleScope.launch {
            withContext(Dispatchers.IO) {
                localViewModel.finishSession(dao, sessionId)
            }
            startFullSync(requireContext())
            val state = viewModel.uiState.value as? UiState.OutcomeSessionMenu
            state?.prevState?.let { viewModel.setActiveUi(it) }
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
