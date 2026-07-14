package com.pristha.medreminder.ui.caregiver

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.pristha.medreminder.R
import com.pristha.medreminder.alarm.AlarmScheduler
import com.pristha.medreminder.data.AppDatabase
import com.pristha.medreminder.data.entity.Medicine
import com.pristha.medreminder.databinding.ActivityMedicineListBinding
import com.pristha.medreminder.databinding.ItemMedicineBinding
import com.pristha.medreminder.util.TimeUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Caregiver: list of medicines with edit/delete + add FAB (plan §6.4). */
class MedicineListActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMedicineListBinding
    private val adapter = MedicineAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMedicineListBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.medicineList.layoutManager = LinearLayoutManager(this)
        binding.medicineList.adapter = adapter

        binding.addFab.setOnClickListener {
            startActivity(Intent(this, AddEditMedicineActivity::class.java))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                AppDatabase.get(this@MedicineListActivity)
                    .medicineDao().activeFlow()
                    .collect { adapter.submit(it) }
            }
        }
    }

    private fun confirmDelete(medicine: Medicine) {
        AlertDialog.Builder(this)
            .setTitle(R.string.confirm_delete_title)
            .setMessage(getString(R.string.confirm_delete_msg, medicine.name))
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        AlarmScheduler(this@MedicineListActivity).cancelAll(medicine)
                        AppDatabase.get(this@MedicineListActivity)
                            .medicineDao().softDelete(medicine.id)
                    }
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private inner class MedicineAdapter : RecyclerView.Adapter<MedicineAdapter.VH>() {

        private val items = mutableListOf<Medicine>()

        fun submit(list: List<Medicine>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        inner class VH(val binding: ItemMedicineBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(ItemMedicineBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val medicine = items[position]
            val b = holder.binding
            b.nameText.text = medicine.name
            b.doseText.text = medicine.doseText
            b.timesText.text = medicine.timeList()
                .joinToString("  ·  ") { TimeUtils.formatClock(it) }
            val photo = medicine.photoUriList().firstOrNull()
            if (photo != null) {
                b.photo.setImageURI(Uri.parse(photo))
            }
            if (photo == null || b.photo.drawable == null) {
                b.photo.setImageResource(R.drawable.ic_pill)
            }
            b.root.setOnClickListener {
                startActivity(
                    Intent(this@MedicineListActivity, AddEditMedicineActivity::class.java)
                        .putExtra(AddEditMedicineActivity.EXTRA_MEDICINE_ID, medicine.id)
                )
            }
            b.deleteButton.setOnClickListener { confirmDelete(medicine) }
        }
    }
}
