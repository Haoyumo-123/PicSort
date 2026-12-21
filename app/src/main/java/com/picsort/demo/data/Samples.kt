package com.picsort.demo.data

import com.picsort.demo.R
import com.picsort.demo.domain.Media

data class Album(val name: String, val cover: Int)

object Samples {
    val albums = listOf(
        Album("相机", R.drawable.lake),
        Album("截图", R.drawable.settings_sample),
        Album("下载", R.drawable.architecture),
        Album("录屏", R.drawable.ocean),
        Album("微信", R.drawable.coffee),
        Album("其他", R.drawable.sunset),
    )

    val media = listOf(
        Media("city", "城市余晖.jpg", R.drawable.city, "相机", 19, 3_900_000, 247, 131),
        Media("coast", "晴日海岸.jpg", R.drawable.coast, "相机", 18, 4_800_000, 510, 675),
        Media("mountain", "湖畔雪山.jpg", R.drawable.mountain, "相机", 17, 5_200_000, 524, 818),
        Media("lake", "山间湖泊.jpg", R.drawable.lake, "相机", 16, 5_900_000, 446, 240),
        Media("wave", "海浪日落.mp4", R.drawable.wave, "录屏", 15, 128_000_000, 576, 324, 154),
        Media("flower", "枝头花开.jpg", R.drawable.flower, "相机", 14, 2_800_000, 120, 98),
        Media("screenshot", "系统设置.png", R.drawable.settings_sample, "截图", 13, 1_100_000, 408, 231),
        Media("architecture", "光影建筑.jpg", R.drawable.architecture, "下载", 12, 8_400_000, 444, 224),
        Media("ocean", "海边.mp4", R.drawable.ocean, "录屏", 11, 22_600_000, 576, 324, 47),
        Media("coffee", "午后咖啡.jpg", R.drawable.coffee, "微信", 10, 3_200_000, 432, 204),
        Media("sunset", "落日金光.jpg", R.drawable.sunset, "其他", 9, 7_800_000, 440, 209),
        Media("ridge", "远山云霞.jpg", R.drawable.ridge, "截图", 8, 2_400_000, 120, 92),
        Media("street", "山城小巷.jpg", R.drawable.street, "微信", 7, 4_700_000, 183, 161),
        Media("wildflowers", "花园绣球.jpg", R.drawable.wildflowers, "下载", 6, 5_900_000, 191, 155),
        Media("coast_clip", "潮汐.mp4", R.drawable.wave, "其他", 5, 15_400_000, 576, 324, 32),
    )
    val byId = media.associateBy(Media::id)
}
