package com.example.wmswherther.Fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.wmsRemote.data.db.MainDB
import com.example.wmsRemote.databinding.FragmentAssemblyBinding
import com.example.wmsRemote.viewModel.AssemblyViewModel
import com.example.wmswherther.Adapters.AssemblyMenuAdapter
import com.example.wmswherther.viewModel.MainViewModel

class PickerFragment : Fragment() {
    private var _binding: FragmentAssemblyBinding? = null
    private val binding
        get() = _binding ?: throw IllegalStateException("Binding for FragmentAssemblyBinding")
    private val viewModel: MainViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val dao = MainDB.getDB(requireActivity()).getDao()
        val localViewModel = ViewModelProvider(requireActivity()).get(AssemblyViewModel::class)
        _binding = FragmentAssemblyBinding.inflate(inflater)

        val adapter = AssemblyMenuAdapter(listOf(), this, viewModel, localViewModel, dao)
        val recyclerView: RecyclerView = binding.rwAssemblyMenu
        recyclerView.layoutManager = LinearLayoutManager(requireActivity())
        recyclerView.adapter = adapter

        localViewModel.items.observe(viewLifecycleOwner) { items ->
            adapter.updateMenuItems(items)
        }

        // Запускаем синхронизацию при входе на экран
        startFullSync(requireContext())

        with(binding) {
            swipe.setOnRefreshListener {
                startFullSync(requireContext())
            }

            WorkManager.getInstance(requireContext())
                .getWorkInfosByTagLiveData("WMS_SYNC")
                .observe(viewLifecycleOwner) { workInfos ->
                    if (workInfos.isNullOrEmpty()) return@observe

                    val isSyncing = workInfos.any {
                        it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED
                    }

                    swipe.isRefreshing = isSyncing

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

                    val isAllFinished = workInfos.all { it.state == WorkInfo.State.SUCCEEDED }
                    if (isAllFinished) {
                        localViewModel.loadSessions(dao)
                    }
                }
        }

        return binding.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        // На случай, если пользователь закроет экран во время синхронизации, снимаем блокировку касаний
        requireActivity().window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        _binding = null
    }
}
