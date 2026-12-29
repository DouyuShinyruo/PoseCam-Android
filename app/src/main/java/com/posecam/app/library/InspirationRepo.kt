package com.posecam.app.library

import com.posecam.app.R

data class InspirationItem(val name: String, val resName: String, val resId: Int)

data class InspirationCategory(val title: String, val items: List<InspirationItem>)

/** 内置灵感库（本地素材，离线可用）。后续可扩展为云端 JSON 下发。 */
object InspirationRepo {

    val categories: List<InspirationCategory> = listOf(
        InspirationCategory(
            "街拍",
            listOf(
                InspirationItem("靠墙站立", "insp_street_wall", R.drawable.insp_street_wall),
                InspirationItem("行走回头", "insp_street_walk", R.drawable.insp_street_walk)
            )
        ),
        InspirationCategory(
            "户外",
            listOf(
                InspirationItem("张开双臂", "insp_outdoor_arms", R.drawable.insp_outdoor_arms),
                InspirationItem("跳跃定格", "insp_outdoor_jump", R.drawable.insp_outdoor_jump)
            )
        ),
        InspirationCategory(
            "美食",
            listOf(
                InspirationItem("俯拍餐桌", "insp_food_table", R.drawable.insp_food_table),
                InspirationItem("举杯特写", "insp_food_toast", R.drawable.insp_food_toast)
            )
        ),
        InspirationCategory(
            "多人",
            listOf(
                InspirationItem("背靠背", "insp_duo_back", R.drawable.insp_duo_back),
                InspirationItem("高低错落", "insp_duo_level", R.drawable.insp_duo_level)
            )
        ),
        InspirationCategory(
            "自拍",
            listOf(
                InspirationItem("剪刀手", "insp_self_peace", R.drawable.insp_self_peace),
                InspirationItem("托腮微笑", "insp_self_chin", R.drawable.insp_self_chin)
            )
        ),
        InspirationCategory(
            "室内",
            listOf(
                InspirationItem("窗边光影", "insp_indoor_window", R.drawable.insp_indoor_window),
                InspirationItem("放松坐姿", "insp_indoor_sit", R.drawable.insp_indoor_sit)
            )
        )
    )

    // 用静态 R 引用而不是 getIdentifier 反射查找：
    // 资源压缩器（shrinkResources）能识别静态引用，不会误删内置素材。
    private val byResName: Map<String, Int> =
        categories.flatMap { it.items }.associate { it.resName to it.resId }

    /** 按持久化的名称（如 "insp_street_walk"）取 drawable 资源 id。 */
    fun resId(resName: String): Int? = byResName[resName]
}
