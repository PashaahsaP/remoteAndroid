package com.example.wmswherther.Adapters

import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.add
import androidx.fragment.app.commit
import androidx.fragment.app.replace
import androidx.lifecycle.viewModelScope
import androidx.recyclerview.widget.RecyclerView
import com.example.wmsRemote.R
import com.example.wmsRemote.data.enums.OperationType
import com.example.wmswherther.Classes.TaskMenuItem
import com.example.wmswherther.Classes.UiState
import com.example.wmswherther.Fragments.IncomeFragment
import com.example.wmswherther.Fragments.IncomeSessionFragment
import com.example.wmswherther.data.db.Repositories.IncomeRepository
import com.example.wmswherther.data.factory.ChangeFactory
import com.example.wmswherther.viewModel.IncomeMenuViewModel
import com.example.wmswherther.viewModel.MainViewModel
import com.google.gson.Gson
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

class IncomeMenuAdapter(
    var data: List<TaskMenuItem>,
    var fragment: Fragment,
    var viewModel: MainViewModel,
    var incomeRepo: IncomeRepository
): RecyclerView.Adapter<IncomeMenuViewHolder>() {
    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): IncomeMenuViewHolder {
        val inventoryView = LayoutInflater.from(parent.context)
            .inflate(R.layout.tasks_menu,parent,false)

        return IncomeMenuViewHolder(inventoryView)
    }

    override fun onBindViewHolder(
        holder: IncomeMenuViewHolder,
        position: Int
    ) {
        holder.container.setOnClickListener {
            println("in OnBindView")
            // TODO когда сделаю контроль состояния пользователя надо обновить статус сессии
            //change status
            // if return null, refresh a page
            //if ok replace page on a sesstion page
            var newFragment = IncomeSessionFragment()
            val bundle = Bundle().apply {
                putString("id", data[position].number.toString())//number contain sessionId
            }
            newFragment.arguments = bundle
            viewModel.viewModelScope.launch {
                setStartSessionTime(sessionId = data[position].number, incomeRepo)
            }
            fragment.parentFragmentManager.commit {
                setCustomAnimations(
                    R.anim.slide_in_right, // enter
                    R.anim.slide_out_left,  // exit
                    R.anim.slide_in_left,   // popEnter
                    R.anim.slide_out_right  // popExit
                )
                replace(R.id.fragmentContainer, newFragment)
                addToBackStack(null)

            }
            viewModel.setActiveUi(UiState.IncomeSessionMenu(prevState = viewModel.uiState.value))
            println("end OnBindView")
        }
        var item = data[position]
        holder.tvDate.text = item.date
        holder.tvNumber.text = ""
        holder.tvProgress.text = item.progress
        holder.tvSupplier.text = item.supplier
    }

    override fun getItemCount(): Int {
        return data.count()
    }

    fun updateMenuItems(newData: List<TaskMenuItem>){
        data = newData
        notifyDataSetChanged()

    }

}
suspend fun setStartSessionTime(sessionId: String, incomeRepo: IncomeRepository){
    var session = incomeRepo.getIncomeSessionById(sessionId)
    if(session != null) {
        var newSession = session.copy(startedAt = System.currentTimeMillis())
        var change = ChangeFactory.create(
            payloadBefore = Gson().toJson(session),
            payload = Gson().toJson(newSession),
            operationType = OperationType.UpdateIncomeSession,
            entityId = sessionId,
            supplierId = session.supplierId
        )
        incomeRepo.updateIncomeSessionAsync(newSession, change)
    }
}