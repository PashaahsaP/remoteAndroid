package com.example.wmswherther.Fragments

import android.content.Context
import android.graphics.Path
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.wmsRemote.data.db.MainDB
import com.example.wmsRemote.databinding.FragmentOutcomeBinding
import com.example.wmswherther.Adapters.OutcomeMenuAdapter
import com.example.wmswherther.Classes.TaskMenuItem
import com.example.wmswherther.data.db.Repositories.OutcomeRepository
import com.example.wmswherther.data.db.SyncWorker
import com.example.wmswherther.data.enums.SyncType
import com.example.wmswherther.viewModel.MainViewModel
import com.example.wmswherther.viewModel.OutcomeMenuViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.getValue

class OutcomeFragment : Fragment() {

    private var _binding: FragmentOutcomeBinding? = null
    private val binding
        get() = _binding ?: throw IllegalStateException("Binding for FragmentIncome")
    private val viewModel: MainViewModel by activityViewModels()


    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        lifecycleScope.launch {

        }
        val localViewModel = ViewModelProvider(requireActivity()).get(OutcomeMenuViewModel::class)
        var outcomeRepo = OutcomeRepository(dao = MainDB.getDB(requireActivity()).getDao())

        _binding = FragmentOutcomeBinding.inflate(inflater)
        var adapter = OutcomeMenuAdapter(listOf(), this, viewModel, outcomeRepo)
        var recyclerView: RecyclerView = binding.rwIncomeMenu
        recyclerView.layoutManager = LinearLayoutManager(requireActivity())
        recyclerView.adapter = adapter

        localViewModel.tasksList.observe(requireActivity(), Observer { items ->
            adapter.updateMenuItems(items)
        })

        lifecycleScope.launch {
            pullChanges(requireActivity())
            pushChanges(requireActivity())
            var data: List<TaskMenuItem> = listOf()
            withContext(Dispatchers.IO) {
                data = localViewModel.updateSupplierList(outcomeRepo)
            }
            withContext(Dispatchers.Main) {
                localViewModel.setTaskCollection(data)
            }
        }
        with(binding) {
            pullChanges(requireActivity())
            pushChanges(requireActivity())
            swipe.setOnRefreshListener {
                startFullSync(requireContext())
            }
            WorkManager.getInstance(requireContext())
                .getWorkInfosByTagLiveData("WMS_SYNC")
                .observe(viewLifecycleOwner) { workInfos ->
                    if (workInfos.isNullOrEmpty()) return@observe

                    // Проверяем, идет ли сейчас любая из задач (PUSH или PULL)
                    val isSyncing = workInfos.any {
                        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                    }

                    // Управляем крутилкой свайпа
                    swipe.isRefreshing = isSyncing

                    // Блокируем нажатия на экран во время синхронизации
                    if (isSyncing) {
                        requireActivity().window.setFlags(
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        )
                    } else {
                        requireActivity().window.clearFlags(
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        )
                    }

                    // Когда ВСЕ задачи в цепочке успешно завершились — обновляем данные на экране
                    val isAllFinished = workInfos.all { it.state == WorkInfo.State.SUCCEEDED }
                    if (isAllFinished) {
                        lifecycleScope.launch {
                            val data = withContext(Dispatchers.IO) {
                                localViewModel.updateSupplierList(outcomeRepo)
                            }
                            localViewModel.setTaskCollection(data)
                        }
                    }
                }
        }



        return binding.root

    }
}

private fun pullChanges(requireActivity: FragmentActivity) {
    val data = Data.Builder()
        .putString("sync_type", "FULL")
        .build()

    val request =
        OneTimeWorkRequestBuilder<SyncWorker>()
            .addTag("WMS_SYNC_TAG")
            .setInputData(data)
            .build()

    WorkManager.getInstance(requireActivity)
        .enqueue(request)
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
/*
fun startFullSync(context: Context) {
    val pushRequest = OneTimeWorkRequestBuilder<SyncWorker>()
        .setInputData(workDataOf("sync_type" to SyncType.PUSH.name))
        .addTag("WMS_SYNC")
        .build()

    val pullRequest = OneTimeWorkRequestBuilder<SyncWorker>()
        .setInputData(workDataOf("sync_type" to SyncType.FULL.name)) // ваши данные
    .addTag("WMS_SYNC")
        .build()

    // Запускаем строго друг за другом, не создавая дублей при повторном свайпе
    WorkManager.getInstance(context)
        .beginUniqueWork("WMS_SYNC_CHAIN", ExistingWorkPolicy.KEEP, pushRequest)
        .then(pullRequest)
        .enqueue()
}*/
