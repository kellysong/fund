package com.sjl.fund.mvi

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.widget.*
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.*
import com.chad.library.adapter.base.listener.OnItemDragListener
import com.chad.library.adapter.base.viewholder.BaseViewHolder
import com.google.android.material.tabs.TabLayout
import com.sjl.core.mvvm.BaseViewModelActivity
import com.sjl.core.util.log.LogUtils
import com.sjl.fund.R
import com.sjl.fund.adapter.FundListAdapter
import com.sjl.fund.adapter.IndexListAdapter
import com.sjl.fund.db.repository.FundGroupRepository
import com.sjl.fund.db.repository.FundInfoRepository
import com.sjl.fund.entity.FundGroup
import com.sjl.fund.entity.FundInfo
import com.sjl.fund.mvvm.FundDetailActivity
import com.sjl.fund.net.RetrofitClient
import com.sjl.fund.util.DateUtils
import com.sjl.fund.util.MoneyUtils
import com.sjl.fund.util.ExcelImportHelper
import kotlinx.android.synthetic.main.fund_list_activity.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import retrofit2.await
import java.text.SimpleDateFormat
import java.util.*

/**
 * 主页 - 基金列表（双Tab + 指数行情）
 * @author Kelly
 * @version 3.0.0
 */
class FundListActivity2 : BaseViewModelActivity<FundListViewModel2>() {

    override fun getLayoutId(): Int = R.layout.fund_list_activity

    override fun providerVMClass(): Class<FundListViewModel2>? = FundListViewModel2::class.java

    private val TAG = this.javaClass.simpleName
    private var createAdapter: FundListAdapter? = null
    private val timer = Timer()
    private var searchDialog: Dialog? = null
    private var searchAdapter: FundListAdapter? = null
    private var indexAdapter: IndexListAdapter? = null

    // 分页相关
    private var currentPage = 0
    private val pageSize = 20
    private var allFundList: List<FundInfo> = emptyList()

    private val REQUEST_CODE_IMPORT = 1001

    // 当前选中的分组ID（对应 fund_group.id / FundInfo.fundType）
    private var currentGroupId = 0
    // 动态分组列表（0=自选、1=其它为内置，>=2 为自定义）
    private var fundGroups: MutableList<FundGroup> = mutableListOf()

    override fun initView() {
        swipeRefreshLayout.setColorSchemeColors(resources.getColor(R.color.colorPrimary))
        recycleView.layoutManager = LinearLayoutManager(this)
        createAdapter = FundListAdapter(null)

        // 拖拽监听
        val listener = object : OnItemDragListener {
            override fun onItemDragStart(viewHolder: RecyclerView.ViewHolder, pos: Int) {
                val holder = viewHolder as BaseViewHolder
                val startColor = Color.WHITE
                val endColor = Color.rgb(245, 245, 245)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    val v = ValueAnimator.ofArgb(startColor, endColor)
                    v.addUpdateListener { animation -> holder.itemView.setBackgroundColor(animation.animatedValue as Int) }
                    v.duration = 300
                    v.start()
                }
            }

            override fun onItemDragMoving(source: RecyclerView.ViewHolder, from: Int, target: RecyclerView.ViewHolder, to: Int) {}

            override fun onItemDragEnd(viewHolder: RecyclerView.ViewHolder, pos: Int) {
                val holder = viewHolder as BaseViewHolder
                val startColor = Color.rgb(245, 245, 245)
                val endColor = Color.WHITE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    val v = ValueAnimator.ofArgb(startColor, endColor)
                    v.addUpdateListener { animation -> holder.itemView.setBackgroundColor(animation.animatedValue as Int) }
                    v.duration = 300
                    v.start()
                }
                viewModel.dispatch(FundListIntent.SortData(createAdapter!!.data))
            }
        }

        createAdapter?.apply {
            draggableModule.isDragEnabled = true
            draggableModule.setOnItemDragListener(listener)

            // 启用加载更多
            loadMoreModule.isEnableLoadMore = true
            loadMoreModule.setOnLoadMoreListener {
                loadMoreData()
            }
        }

        // 侧滑菜单（编辑/删除）必须在 setAdapter 之前设置
        setupSwipeMenu()

        recycleView.adapter = createAdapter

        // 初始化指数水平滚动列表
        initIndexRecyclerView()

        // 初始化TabLayout
        initTabLayout()

        // 顶部指数点击 -> 进入板块主力资金流向二级页面（不论点击哪个指数）
        indexAdapter?.setOnItemClickListener { _, _, _ ->
            val intent = Intent(this@FundListActivity2, SectorFlowActivity::class.java)
            startActivity(intent)
        }

        // 标题栏左侧美股入口
        iv_us_stock.setOnClickListener {
            val intent = Intent(this@FundListActivity2, UsStockActivity::class.java)
            startActivity(intent)
        }
    }

    /**
     * 侧滑菜单：编辑 / 删除（SwipeRecyclerView 原生菜单）
     */
    private fun setupSwipeMenu() {
        recycleView.setSwipeMenuCreator { _, rightMenu, position ->
            // 加载更多 footer（如"没有更多数据"）不是基金数据，不创建侧滑菜单
            if (position >= (createAdapter?.data?.size ?: 0)) {
                return@setSwipeMenuCreator
            }
            // 编辑按钮
            val editItem = com.yanzhenjie.recyclerview.SwipeMenuItem(this)
                .setWidth((80 * resources.displayMetrics.density).toInt())
                .setHeight(ViewGroup.LayoutParams.MATCH_PARENT)
                .setBackgroundColor(Color.parseColor("#FF9800"))
                .setText("编辑")
                .setTextColor(Color.WHITE)
                .setTextSize(16)
            rightMenu.addMenuItem(editItem)

            // 删除按钮
            val deleteItem = com.yanzhenjie.recyclerview.SwipeMenuItem(this)
                .setWidth((80 * resources.displayMetrics.density).toInt())
                .setHeight(ViewGroup.LayoutParams.MATCH_PARENT)
                .setBackgroundColor(Color.parseColor("#FF4444"))
                .setText("删除")
                .setTextColor(Color.WHITE)
                .setTextSize(16)
            rightMenu.addMenuItem(deleteItem)
        }

        recycleView.setOnItemMenuClickListener { menuBridge, adapterPosition ->
            menuBridge.closeMenu()
            val fundInfo = createAdapter?.data?.getOrNull(adapterPosition) ?: return@setOnItemMenuClickListener
            when (menuBridge.position) {
                0 -> showEditDialog(fundInfo)
                1 -> showDeleteConfirmDialog(fundInfo, adapterPosition)
            }
        }
    }

    /**
     * 初始化指数水平滚动列表
     */
    private fun initIndexRecyclerView() {
        rv_index.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        indexAdapter = IndexListAdapter()
        rv_index.adapter = indexAdapter
    }

    /**
     * 初始化TabLayout
     */
    private fun initTabLayout() {
        // 分组管理入口放在 Tab 栏最右侧
        iv_group_manage.setOnClickListener { showGroupManageDialog() }

        tl_fund_type.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                // tab.tag 存的是分组ID，不再用 position 当分组，增删分组后也不会串位
                currentGroupId = tab?.tag as? Int ?: 0
                viewModel.dispatch(FundListIntent.SwitchTab(currentGroupId))
                viewModel.dispatch(FundListIntent.RefreshData)
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })
        reloadTabs()
    }

    /** 从数据库重建 Tab，保留当前选中的分组 */
    private fun reloadTabs(selectId: Int = currentGroupId) {
        fundGroups = FundGroupRepository.listFundGroups()
        tl_fund_type.removeAllTabs()
        fundGroups.forEach { group ->
            tl_fund_type.addTab(tl_fund_type.newTab().setText(group.name).setTag(group.id))
        }
        val index = fundGroups.indexOfFirst { it.id == selectId }
        val target = if (index >= 0) index else 0
        // 先同步分组ID，防止 selectTab 回调晚于数据刷新导致 LoadSuccess 被丢弃
        currentGroupId = fundGroups.getOrNull(target)?.id ?: 0
        tl_fund_type.selectTab(tl_fund_type.getTabAt(target))
    }

    /** 用数据库分组动态填充分类单选组（“自选/其它”及所有自定义分组） */
    private fun setupGroupRadioGroup(group: RadioGroup, selectedId: Int) {
        group.removeAllViews()
        fundGroups = FundGroupRepository.listFundGroups()
        val dp = { value: Int -> (value * resources.displayMetrics.density).toInt() }
        fundGroups.forEach { item ->
            val radio = RadioButton(this).apply {
                id = View.generateViewId()
                text = item.name
                tag = item.id
                textSize = 14f
                setTextColor(Color.parseColor("#333333"))
                setButtonDrawable(resources.getDrawable(R.drawable.selector_radio, theme))
                setPadding(dp(4), dp(8), dp(4), dp(8))
                isChecked = item.id == selectedId
                layoutParams = RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            group.addView(radio)
        }
    }

    private fun selectedGroupId(group: RadioGroup): Int =
        (group.findViewById<RadioButton>(group.checkedRadioButtonId)?.tag as? Int)
            ?: fundGroups.firstOrNull()?.id ?: 0

    /** 分组管理：新增 / 重命名 / 删除 / 拖动排序，删除时组内基金迁入其它分组 */
    private fun showGroupManageDialog() {
        val dp = { value: Int -> (value * resources.displayMetrics.density).toInt() }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            setBackgroundResource(R.drawable.bg_dialog_rounded)
        }
        container.addView(TextView(this).apply {
            text = "分组管理（长按拖动排序）"
            textSize = 18f
            setTextColor(Color.parseColor("#333333"))
            setTypeface(null, android.graphics.Typeface.BOLD)
        })

        fundGroups = FundGroupRepository.listFundGroups().toMutableList()
        lateinit var adapter: GroupManageAdapter
        adapter = GroupManageAdapter(fundGroups) { group, action ->
            when (action) {
                "rename" -> showRenameGroupDialog(group) {
                    fundGroups = FundGroupRepository.listFundGroups().toMutableList()
                    adapter.submitList(fundGroups)
                    reloadTabs()
                }
                "delete" -> {
                    if (fundGroups.size <= 1) {
                        showAlertDialog("提示", "至少保留一个分组")
                        return@GroupManageAdapter
                    }
                    val count = FundGroupRepository.countFundsByGroup(group.id)
                    val target = fundGroups.firstOrNull { it.id != group.id }
                        ?: return@GroupManageAdapter
                    showAlertDialog(
                        "删除分组",
                        "「${group.name}」中的 $count 只基金将移动到「${target.name}」，确定删除？",
                        onConfirm = {
                            FundGroupRepository.deleteFundGroup(group.id, target.id)
                            if (currentGroupId == group.id) currentGroupId = target.id
                            fundGroups = FundGroupRepository.listFundGroups().toMutableList()
                            adapter.submitList(fundGroups)
                            reloadTabs(currentGroupId)
                        }
                    )
                }
            }
        }
        val recyclerView = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@FundListActivity2)
            this.adapter = adapter
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(56 * fundGroups.size.coerceAtMost(6))
            ).apply { topMargin = dp(12) }
        }
        container.addView(recyclerView)

        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.Callback() {
            override fun getMovementFlags(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder
            ): Int = makeMovementFlags(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0)

            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.adapterPosition
                val to = target.adapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                java.util.Collections.swap(fundGroups, from, to)
                adapter.notifyItemMoved(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {}
            override fun isLongPressDragEnabled(): Boolean = true
            override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
                super.onSelectedChanged(viewHolder, actionState)
                if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                    viewHolder?.itemView?.alpha = 0.85f
                }
            }
            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                viewHolder.itemView.alpha = 1f
                // 拖动结束，把新顺序写回数据库并同步 Tab
                FundGroupRepository.saveGroupOrder(fundGroups)
                reloadTabs()
            }
        })
        touchHelper.attachToRecyclerView(recyclerView)

        val dialog = Dialog(this).apply {
            setContentView(container)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(true)
            setCanceledOnTouchOutside(true)
        }
        val etName = EditText(this).apply {
            hint = "输入新分组名称"
            isSingleLine = true
            textSize = 14f
            setBackgroundResource(R.drawable.bg_search_input)
            setPadding(dp(12), 0, dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { topMargin = dp(16) }
        }
        container.addView(etName)
        // 按钮样式与“添加单个基金”弹窗一致：取消灰字 + 确定蓝底圆角
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, dp(20), 0, 0)
        }
        btnRow.addView(TextView(this).apply {
            text = "取消"
            textSize = 14f
            setTextColor(Color.parseColor("#999999"))
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)
            )
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { dialog.dismiss() }
        })
        btnRow.addView(TextView(this).apply {
            text = "添加分组"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_confirm_button)
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)
            ).apply { leftMargin = dp(12) }
            setPadding(dp(20), 0, dp(20), 0)
            setOnClickListener {
                val name = etName.text.toString().trim()
                if (name.isEmpty()) {
                    etName.error = "请输入分组名称"
                    return@setOnClickListener
                }
                if (fundGroups.any { it.name == name }) {
                    etName.error = "分组名称已存在"
                    return@setOnClickListener
                }
                val newGroup = FundGroupRepository.addFundGroup(name)
                etName.setText("")
                fundGroups = FundGroupRepository.listFundGroups().toMutableList()
                adapter.submitList(fundGroups)
                reloadTabs(newGroup.id)
            }
        })
        container.addView(btnRow)

        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.85).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    /** 分组管理列表 Adapter */
    private inner class GroupManageAdapter(
        private var groups: MutableList<FundGroup>,
        private val onAction: (FundGroup, String) -> Unit
    ) : RecyclerView.Adapter<GroupManageAdapter.VH>() {

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvName: TextView = view.findViewById(R.id.tv_group_name)
            val tvRename: TextView = view.findViewById(R.id.tv_rename)
            val tvDelete: TextView = view.findViewById(R.id.tv_delete)
        }

        fun submitList(list: MutableList<FundGroup>) {
            groups = list
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = layoutInflater.inflate(R.layout.item_group_manage, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val group = groups[position]
            val count = FundGroupRepository.countFundsByGroup(group.id)
            holder.tvName.text = "${group.name}  (${count}只)"
            holder.tvRename.setOnClickListener { onAction(group, "rename") }
            holder.tvDelete.setOnClickListener { onAction(group, "delete") }
        }

        override fun getItemCount(): Int = groups.size
    }

    private fun showRenameGroupDialog(group: FundGroup, onDone: () -> Unit) {
        val dp = { value: Int -> (value * resources.displayMetrics.density).toInt() }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(12))
            setBackgroundResource(R.drawable.bg_dialog_rounded)
        }
        container.addView(TextView(this).apply {
            text = "重命名分组"
            textSize = 18f
            setTextColor(Color.parseColor("#333333"))
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        val etName = EditText(this).apply {
            setText(group.name)
            setSelection(text.length)
            isSingleLine = true
            textSize = 14f
            setBackgroundResource(R.drawable.bg_search_input)
            setPadding(dp(12), 0, dp(12), 0)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
            ).apply { topMargin = dp(16) }
        }
        container.addView(etName)
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, dp(20), 0, 0)
        }
        val dialog = Dialog(this).apply {
            setContentView(container)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(true)
            setCanceledOnTouchOutside(true)
        }
        btnRow.addView(TextView(this).apply {
            text = "取消"
            textSize = 14f
            setTextColor(Color.parseColor("#999999"))
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)
            )
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener { dialog.dismiss() }
        })
        btnRow.addView(TextView(this).apply {
            text = "确定"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_confirm_button)
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)
            ).apply { leftMargin = dp(12) }
            setPadding(dp(20), 0, dp(20), 0)
            setOnClickListener {
                val name = etName.text.toString().trim()
                if (name.isEmpty()) {
                    etName.error = "请输入分组名称"
                    return@setOnClickListener
                }
                if (fundGroups.any { it.id != group.id && it.name == name }) {
                    etName.error = "分组名称已存在"
                    return@setOnClickListener
                }
                FundGroupRepository.renameFundGroup(group.id, name)
                dialog.dismiss()
                onDone()
            }
        })
        container.addView(btnRow)
        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.85).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }


    /**
     * 显示删除确认对话框（优化版）
     */
    private fun showDeleteConfirmDialog(fundInfo: FundInfo, position: Int) {
        val contentView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val dp0 = (20 * resources.displayMetrics.density).toInt()
            setPadding(dp0, dp0, dp0, dp0)
            setBackgroundResource(R.drawable.bg_dialog_rounded)
        }

        val titleText = TextView(this).apply {
            text = "删除确认"
            textSize = 18f
            setTextColor(Color.parseColor("#333333"))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        contentView.addView(titleText)

        val msgText = TextView(this).apply {
            text = "确定从「${fundGroups.firstOrNull { it.id == currentGroupId }?.name ?: "当前分组"}」移除 ${fundInfo.name}(${fundInfo.fundcode})?\n其它分组中的同一基金不受影响。"
            textSize = 14f
            setTextColor(Color.parseColor("#666666"))
            setPadding(0, 20, 0, 0)
        }
        contentView.addView(msgText)

        val dp = { value: Int -> (value * resources.displayMetrics.density).toInt() }
        val btnLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, dp(20), 0, 0)
        }

        val dialog = Dialog(this).apply {
            setContentView(contentView)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCanceledOnTouchOutside(false)
            setCancelable(false)
        }

        val cancelBtn = TextView(this).apply {
            text = "取消"
            textSize = 14f
            setTextColor(Color.parseColor("#999999"))
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)
            )
            setPadding(dp(16), 0, dp(16), 0)
            setOnClickListener {
                dialog.dismiss()
                createAdapter?.notifyItemChanged(position)
            }
        }

        val confirmBtn = TextView(this).apply {
            text = "删除"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_confirm_button)
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(36)
            ).apply { setMargins(dp(12), 0, 0, 0) }
            setPadding(dp(20), 0, dp(20), 0)
            setOnClickListener {
                viewModel.dispatch(FundListIntent.DeleteFund(fundInfo.fundcode, fundInfo.fundType))
                createAdapter?.removeAt(position)
                dialog.dismiss()
            }
        }

        btnLayout.addView(cancelBtn)
        btnLayout.addView(confirmBtn)
        contentView.addView(btnLayout)

        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.85).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    override fun initListener() {
        // 下拉刷新
        swipeRefreshLayout.setOnRefreshListener {
            swipeRefreshLayout.isRefreshing = true
            viewModel.dispatch(FundListIntent.RefreshData)
            viewModel.dispatch(FundListIntent.LoadIndexData)
        }

        // 列表点击进入详情（编辑/删除走侧滑菜单）
        createAdapter?.setOnItemClickListener { adapter, view, position ->
            val temp = createAdapter!!.data[position]
            val intent = Intent(this@FundListActivity2, FundDetailActivity::class.java)
            intent.putExtra(FundDetailActivity.EXTRA_FUND_CODE, temp.fundcode)
            intent.putExtra(FundDetailActivity.EXTRA_FUND_NAME, temp.name)
            startActivity(intent)
        }

        // 添加按钮
        tv_add.setOnClickListener {
            showPopupMenu(it)
        }

        // 搜索按钮
        iv_search.setOnClickListener {
            showSearchDialog()
        }
    }

    override fun initData() {
        // 初始化时加载指数数据
        viewModel.dispatch(FundListIntent.LoadIndexData)
    }

    /** 显示菜单弹出框 */
    private fun showPopupMenu(anchor: View) {
        val popupView = layoutInflater.inflate(R.layout.popup_menu, null)
        val popupWindow = PopupWindow(popupView, LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT, true)

        popupView.findViewById<TextView>(R.id.tv_single_add).setOnClickListener {
            popupWindow.dismiss()
            showAddDialog()
        }

        popupView.findViewById<TextView>(R.id.tv_batch_import).setOnClickListener {
            popupWindow.dismiss()
            openFilePicker()
        }

        popupView.findViewById<TextView>(R.id.tv_export_template).setOnClickListener {
            popupWindow.dismiss()
            exportTemplate()
        }

        popupView.findViewById<TextView>(R.id.tv_data_backup).setOnClickListener {
            popupWindow.dismiss()
            backupFunds()
        }

        popupWindow.setBackgroundDrawable(getDrawable(R.drawable.bg_popup_menu))
        popupWindow.elevation = 8f
        popupWindow.showAsDropDown(anchor, 0, 0)
    }

    /** 打开文件选择器 */
    private fun openFilePicker() {
        val intent = Intent(Intent.ACTION_GET_CONTENT)
        intent.type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        try {
            startActivityForResult(intent, REQUEST_CODE_IMPORT)
        } catch (e: Exception) {
            val intent2 = Intent(Intent.ACTION_GET_CONTENT)
            intent2.type = "*/*"
            intent2.addCategory(Intent.CATEGORY_OPENABLE)
            startActivityForResult(intent2, REQUEST_CODE_IMPORT)
        }
    }

    /** 数据备份 */
    private fun backupFunds() {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val path = ExcelImportHelper.backupFunds(this@FundListActivity2)
                    withContext(Dispatchers.Main) {
                        showAlertDialog("备份成功", "文件已保存到：\n$path")
                    }
                }
            } catch (e: Exception) {
                LogUtils.e("数据备份失败", e)
                showAlertDialog("备份失败", e.message ?: "未知错误")
            }
        }
    }

    /** 导出模板文件 */
    private fun exportTemplate() {
        lifecycleScope.launch {
            try {
                val uri = ExcelImportHelper.exportTemplate(this@FundListActivity2)

                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                startActivity(Intent.createChooser(shareIntent, "分享模板到"))

            } catch (e: Exception) {
                LogUtils.e("导出模板失败", e)
                showAlertDialog("导出失败", e.message ?: "未知错误")
            }
        }
    }

    /** 处理文件选择结果 */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK && data != null) {
            val uri = data.data
            if (requestCode == REQUEST_CODE_IMPORT && uri != null) {
                showImportCategoryDialog(uri)
            }
        }
    }

    /** 显示导入分类选择对话框 */
    private fun showImportCategoryDialog(uri: Uri) {
        val contentView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val dp0 = (20 * resources.displayMetrics.density).toInt()
            setPadding(dp0, dp0, dp0, dp0)
            setBackgroundResource(R.drawable.bg_dialog_rounded)
        }

        val titleText = TextView(this).apply {
            text = "导入到"
            textSize = 18f
            setTextColor(Color.parseColor("#333333"))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        contentView.addView(titleText)

        val radioGroup = RadioGroup(this).apply {
            orientation = RadioGroup.VERTICAL
            setPadding(0, 16, 0, 0)
        }

        setupGroupRadioGroup(radioGroup, currentGroupId)
        contentView.addView(radioGroup)

        val btnLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, 24, 0, 0)
        }

        val cancelBtn = TextView(this).apply {
            text = "取消"
            textSize = 14f
            setTextColor(Color.parseColor("#999999"))
            setPadding(32, 16, 32, 16)
        }

        val confirmBtn = TextView(this).apply {
            text = "导入"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1677FF"))
            setPadding(40, 16, 40, 16)
        }

        val dialog = Dialog(this).apply {
            setContentView(contentView)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(true)
            setCanceledOnTouchOutside(true)
        }

        cancelBtn.setOnClickListener { dialog.dismiss() }
        confirmBtn.setOnClickListener {
            val fundType = selectedGroupId(radioGroup)
            dialog.dismiss()
            importFromExcel(uri, fundType)
        }

        btnLayout.addView(cancelBtn)
        btnLayout.addView(confirmBtn)
        contentView.addView(btnLayout)

        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.85).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    /** 从Excel导入基金 */
    private fun importFromExcel(uri: Uri, fundType: Int = 0) {
        lifecycleScope.launch {
            try {
                val fundCodes = ExcelImportHelper.importFromExcel(this@FundListActivity2, uri)
                if (fundCodes.isEmpty()) {
                    showAlertDialog("导入失败", "未找到有效的基金代码")
                    return@launch
                }

                var successCount = 0
                for (code in fundCodes) {
                    viewModel.dispatch(FundListIntent.SaveFundCode(code, 0, 0.0, fundType,1))
                    successCount++
                }

                showAlertDialog("导入成功", "成功导入 $successCount 只基金\n请下拉刷新获取数据")

            } catch (e: Exception) {
                LogUtils.e("导入Excel失败", e)
                showAlertDialog("导入失败", "解析文件失败：${e.message}")
            }
        }
    }

    /** 显示搜索对话框 */
    private fun showSearchDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_search, null)
        val etSearch = view.findViewById<EditText>(R.id.et_search)
        val rvResult = view.findViewById<RecyclerView>(R.id.rv_search_result)
        val tvEmpty = view.findViewById<TextView>(R.id.tv_empty)
        val tvCancel = view.findViewById<TextView>(R.id.tv_search_cancel)

        searchAdapter = FundListAdapter(null)
        rvResult.layoutManager = LinearLayoutManager(this)
        rvResult.adapter = searchAdapter

        searchAdapter?.setOnItemClickListener { adapter, v, position ->
            val temp = searchAdapter!!.data[position]
            val intent = Intent(this@FundListActivity2, FundDetailActivity::class.java)
            intent.putExtra(FundDetailActivity.EXTRA_FUND_CODE, temp.fundcode)
            intent.putExtra(FundDetailActivity.EXTRA_FUND_NAME, temp.name)
            startActivity(intent)
            searchDialog?.dismiss()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val keyword = s?.toString()?.trim() ?: ""
                if (keyword.isEmpty()) {
                    rvResult.visibility = View.GONE
                    tvEmpty.visibility = View.VISIBLE
                    tvEmpty.text = "输入关键词搜索已添加的基金"
                } else {
                    searchLocal(keyword, rvResult, tvEmpty)
                }
            }
        })

        tvCancel.setOnClickListener { searchDialog?.dismiss() }

        val searchContentView = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_dialog_rounded)
            addView(view, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }

        searchDialog = Dialog(this).apply {
            setContentView(searchContentView)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(true)
            setCanceledOnTouchOutside(true)
            show()
            window?.setLayout(
                (resources.displayMetrics.widthPixels * 0.9).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
    }

    /** 搜索本地数据库 */
    private fun searchLocal(keyword: String, rvResult: RecyclerView, tvEmpty: TextView) {
        lifecycleScope.launch {
            val allFunds = FundInfoRepository.listFundInfos() ?: emptyList()
            val filtered = allFunds.filter { fund ->
                fund.fundcode.contains(keyword) || fund.name.contains(keyword)
            }

            if (filtered.isEmpty()) {
                rvResult.visibility = View.GONE
                tvEmpty.visibility = View.VISIBLE
                tvEmpty.text = "未找到匹配的基金"
            } else {
                rvResult.visibility = View.VISIBLE
                tvEmpty.visibility = View.GONE
                searchAdapter?.setNewInstance(filtered.toMutableList())
            }
        }
    }

    /** 显示添加对话框（实时搜索） */
    private fun showAddDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_add_fund, null)
        // 包裹白色圆角背景
        val wrapper = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_dialog_rounded)
            addView(view, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        val etFundCode = wrapper.findViewById<EditText>(R.id.et_fund_code)
        val layoutResult = wrapper.findViewById<LinearLayout>(R.id.layout_search_result)
        val tvSearchName = wrapper.findViewById<TextView>(R.id.tv_search_name)
        val tvSearchCode = wrapper.findViewById<TextView>(R.id.tv_search_code)
        val tvSearchType = wrapper.findViewById<TextView>(R.id.tv_search_type)
        val tvSearchCompany = wrapper.findViewById<TextView>(R.id.tv_search_company)
        val layoutNavInfo = wrapper.findViewById<LinearLayout>(R.id.layout_nav_info)
        val tvSearchNav = wrapper.findViewById<TextView>(R.id.tv_search_nav)
        val tvSearchNavDate = wrapper.findViewById<TextView>(R.id.tv_search_nav_date)
        val tvSearchManager = wrapper.findViewById<TextView>(R.id.tv_search_manager)
        val cbHold = wrapper.findViewById<CheckBox>(R.id.cb_hold)
        val etFundMoney = wrapper.findViewById<EditText>(R.id.et_fund_money)
        val rgFundType = wrapper.findViewById<RadioGroup>(R.id.rg_fund_type)
        val tvCancel = wrapper.findViewById<TextView>(R.id.tv_cancel)
        val tvConfirm = wrapper.findViewById<TextView>(R.id.tv_confirm)
        var searchedCode = ""
        var searchedName = ""

        // 按数据库分组填充分类，默认选中当前 Tab 所属分组
        setupGroupRadioGroup(rgFundType, currentGroupId)

        cbHold.setOnCheckedChangeListener { _, isChecked ->
            etFundMoney.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        // 实时搜索：输入6位代码后触发
        etFundCode.addTextChangedListener(object : TextWatcher {
            private var lastSearch = ""
            override fun afterTextChanged(s: Editable?) {
                val code = s?.toString()?.trim() ?: ""
                if (code.length == 6 && code != lastSearch) {
                    lastSearch = code
                    searchFund(code, tvSearchName, tvSearchCode, tvSearchType, tvSearchCompany,
                        layoutResult, layoutNavInfo, tvSearchNav, tvSearchNavDate, tvSearchManager) { c, n ->
                        searchedCode = c; searchedName = n
                    }
                } else if (code.length != 6) {
                    lastSearch = ""
                    layoutResult.visibility = View.GONE
                    searchedCode = ""; searchedName = ""
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        val dialog = Dialog(this).apply {
            setContentView(wrapper)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(true)
            setCanceledOnTouchOutside(true)
        }

        tvCancel.setOnClickListener { dialog.dismiss() }
        tvConfirm.setOnClickListener {
            val fundCode = etFundCode.text.toString().trim()
            if (fundCode.isEmpty()) {
                etFundCode.error = "请输入基金代码"
                return@setOnClickListener
            }
            val isChecked = cbHold.isChecked
            val fundMoney = etFundMoney.text.toString().trim()
            val holdFlag = if (isChecked) 1 else 0
            val holdMoney = if (fundMoney.isNotEmpty()) fundMoney.toDouble() else 0.0
            val fundType = selectedGroupId(rgFundType)
            viewModel.dispatch(FundListIntent.SaveFundCode(fundCode, holdFlag, holdMoney, fundType, 1, searchedName))
            dialog.dismiss()
        }

        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.88).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    private fun searchFund(
        code: String,
        tvName: TextView, tvCode: TextView, tvType: TextView, tvCompany: TextView,
        layout: LinearLayout, layoutNav: LinearLayout,
        tvNav: TextView, tvNavDate: TextView, tvManager: TextView,
        onResult: (code: String, name: String) -> Unit
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val resp = RetrofitClient.api.getFundNameByCode(key = code).await()
                val jsonStr = resp.string()
                val root = JSONObject(jsonStr)
                val datas = root.optJSONArray("Datas") ?: return@launch
                if (datas.length() == 0) return@launch
                val item = datas.getJSONObject(0)
                val name = item.optString("NAME", "")
                val info = item.optJSONObject("FundBaseInfo")
                withContext(Dispatchers.Main) {
                    tvName.text = name
                    tvCode.text = code
                    if (info != null) {
                        tvType.text = info.optString("FTYPE", "")
                        tvCompany.text = info.optString("JJGS", "")
                        val nav = info.optDouble("DWJZ", 0.0)
                        val navDate = info.optString("FSRQ", "")
                        val manager = info.optString("JJJL", "")
                        if (nav > 0) {
                            tvNav.text = nav.toString()
                            tvNavDate.text = navDate
                            layoutNav.visibility = View.VISIBLE
                        } else {
                            layoutNav.visibility = View.GONE
                        }
                        tvManager.text = manager
                    }
                    layout.visibility = View.VISIBLE
                    onResult(code, name)
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    layout.visibility = View.GONE
                }
            }
        }
    }

    /** 显示编辑对话框（自定义美化版） */
    private fun showEditDialog(fundInfo: FundInfo) {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_fund, null)
        // 包裹白色圆角背景
        val wrapper = FrameLayout(this).apply {
            setBackgroundResource(R.drawable.bg_dialog_rounded)
            addView(view, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        val cbHold = wrapper.findViewById<CheckBox>(R.id.cb_hold)
        val etFundMoney = wrapper.findViewById<EditText>(R.id.et_fund_money)
        val tvFundName = wrapper.findViewById<TextView>(R.id.tv_fund_name)
        val tvCancel = wrapper.findViewById<TextView>(R.id.tv_cancel)
        val tvConfirm = wrapper.findViewById<TextView>(R.id.tv_confirm)
        val rgEditType = wrapper.findViewById<RadioGroup>(R.id.rg_edit_type)

        tvFundName.text = "${fundInfo.name} (${fundInfo.fundcode})"
        etFundMoney.setText(MoneyUtils.formatMoney(fundInfo.holdMoney, 2))
        cbHold.isChecked = fundInfo.holdFlag == 1
        etFundMoney.visibility = if (cbHold.isChecked) View.VISIBLE else View.GONE

        // 按数据库分组填充当前所属分类（支持自定义分组）
        setupGroupRadioGroup(rgEditType, fundInfo.fundType)

        cbHold.setOnCheckedChangeListener { _, isChecked ->
            etFundMoney.visibility = if (isChecked) View.VISIBLE else View.GONE
        }

        val dialog = Dialog(this).apply {
            setContentView(wrapper)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(true)
            setCanceledOnTouchOutside(true)
        }

        tvCancel.setOnClickListener { dialog.dismiss() }
        tvConfirm.setOnClickListener {
            val isChecked = cbHold.isChecked
            val fundMoney = etFundMoney.text.toString().trim()
            fundInfo.holdFlag = if (isChecked) 1 else 0
            fundInfo.holdMoney = if (isChecked && fundMoney.isNotEmpty()) fundMoney.toDouble() else 0.0
            // 更新持仓信息（当前分组这条）
            val newFundType = selectedGroupId(rgEditType)
            val oldFundType = fundInfo.fundType
            if (newFundType != oldFundType) {
                // 移动：删除原分组那条，写入新分组；目标分组若已有同代码基金则覆盖
                viewModel.dispatch(
                    FundListIntent.MoveFund(
                        fundInfo.fundcode,
                        oldFundType,
                        fundInfo.copy(fundType = newFundType)
                    )
                )
                val targetName = fundGroups.firstOrNull { it.id == newFundType }?.name ?: "新分组"
                showAlertDialog("已移动", "已将 ${fundInfo.name} 移动到「$targetName」，原分组中的记录已移除。")
            } else {
                viewModel.dispatch(FundListIntent.Update(fundInfo))
            }
            // 分组变化时从当前列表移除，避免界面上还留着已移走的基金
            if (newFundType != oldFundType) {
                val idx = createAdapter?.data?.indexOfFirst { it.fundcode == fundInfo.fundcode } ?: -1
                if (idx >= 0) createAdapter?.removeAt(idx)
            }
            dialog.dismiss()
        }

        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.88).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    /** 通用提示对话框 */
    private fun showAlertDialog(title: String, message: String, onConfirm: (() -> Unit)? = null) {
        val contentView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val dp0 = (20 * resources.displayMetrics.density).toInt()
            setPadding(dp0, dp0, dp0, dp0)
            setBackgroundResource(R.drawable.bg_dialog_rounded)
        }

        val titleText = TextView(this).apply {
            text = title
            textSize = 18f
            setTextColor(Color.parseColor("#333333"))
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        contentView.addView(titleText)

        val msgText = TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(Color.parseColor("#666666"))
            setPadding(0, 16, 0, 0)
        }
        contentView.addView(msgText)

        val btnLayout = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.END
            setPadding(0, 28, 0, 0)
        }

        val dialog = Dialog(this).apply {
            setContentView(contentView)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setCancelable(true)
            setCanceledOnTouchOutside(true)
        }

        val okBtn = TextView(this).apply {
            text = "确定"
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundResource(R.drawable.bg_confirm_button)
            gravity = android.view.Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, (36 * resources.displayMetrics.density).toInt()
            )
            setPadding(40, 0, 40, 0)
            setOnClickListener {
                dialog.dismiss()
                onConfirm?.invoke()
            }
        }
        btnLayout.addView(okBtn)
        contentView.addView(btnLayout)

        dialog.show()
        dialog.window?.setLayout(
            (resources.displayMetrics.widthPixels * 0.85).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    /** 加载更多数据 */
    private fun loadMoreData() {
        val startIndex = (currentPage + 1) * pageSize
        if (startIndex >= allFundList.size) {
            createAdapter?.loadMoreModule?.loadMoreEnd()
            return
        }

        val endIndex = minOf(startIndex + pageSize, allFundList.size)
        val pageData = allFundList.subList(startIndex, endIndex)

        currentPage++
        createAdapter?.addData(pageData)
        createAdapter?.loadMoreModule?.loadMoreComplete()
    }

    override fun onDestroy() {
        super.onDestroy()
        timer.cancel()
    }

    override fun startObserve() {
        lifecycleScope.launch {
            viewModel.viewState.collect { state ->
                when (state) {
                    is FundListUiState.InitSuccess -> {
                        allFundList = state.resData ?: emptyList()
                        currentPage = 0
                        val firstPage = allFundList.take(pageSize)
                        createAdapter?.setNewInstance(firstPage.toMutableList())
                    }
                    is FundListUiState.LoadSuccess -> {
                        // 只处理当前Tab的数据
                        if (state.fundType != currentGroupId) return@collect
                        state.resData?.let { data ->
                            synchronized(TAG) {
                                val existingIndex = createAdapter?.data?.indexOfFirst { it.fundcode == data.fundcode } ?: -1
                                LogUtils.i("update index: $existingIndex")
                                if (existingIndex >= 0) {
                                    createAdapter?.setData(existingIndex, data)
                                } else {
                                    if (data.operateType == 1){
                                        //1为新增基金
                                        createAdapter?.addData(0,data)
                                    }else{
                                        // 新基金插入到列表首位
                                        createAdapter?.addData(data)
                                    }


                                }
                            }
                        }
                    }
                    is FundListUiState.LoadError -> {
                        LogUtils.e("发生异常", state.error)
                        if (swipeRefreshLayout.isRefreshing) {
                            swipeRefreshLayout.isRefreshing = false
                        }
                    }
                    is FundListUiState.LoadFinish -> {
                        if (swipeRefreshLayout.isRefreshing) {
                            swipeRefreshLayout.isRefreshing = false
                        }
                        // 网络加载完成后，同步allFundList与Adapter数据，确保分页排序一致
                        createAdapter?.data?.let { adapterData ->
                            if (adapterData.isNotEmpty()) {
                                allFundList = adapterData.toList()
                                createAdapter?.loadMoreModule?.loadMoreComplete()
                            }
                        }
                    }
                    is FundListUiState.IndexDataLoaded -> {
                        indexAdapter?.setNewInstance(state.indexList.toMutableList())
                    }
                }
            }
        }

        viewModel.dispatch(FundListIntent.RefreshData)

        // 定时刷新
        val df = SimpleDateFormat("HH:mm:ss")
        val nowTime = df.parse(df.format(Date()))
        val beginTime = df.parse("09:30:00")
        val endTime = df.parse("15:00:00")
        val flag = DateUtils.belongCalendar(nowTime, beginTime, endTime)

        if (flag) {
            timer.scheduleAtFixedRate(object : TimerTask() {
                override fun run() {
                    runOnUiThread {
                        viewModel.dispatch(FundListIntent.RefreshData)
                    }
                }
            }, 10000, 10000)
        }
    }
}
