package com.tavi.douban.data

/** 影人作品本地排序：接口不认 sort 参数，年份和评分字段都在，客户端排。 */
object WorksSort {
    enum class Mode(val label: String) {
        DEFAULT("默认"),
        RATING("评分"),
        YEAR("年份"),
    }

    fun sorted(items: List<Work>, mode: Mode): List<Work> = when (mode) {
        Mode.DEFAULT -> items
        Mode.RATING -> items.sortedWith(
            compareByDescending<Work> { it.subject.rating ?: -1.0 }
                .thenByDescending { yearOf(it) }
                .thenBy { it.subject.id },
        )
        Mode.YEAR -> items.sortedWith(
            compareByDescending<Work> { yearOf(it) }
                .thenByDescending { it.subject.rating ?: -1.0 }
                .thenBy { it.subject.id },
        )
    }

    private fun yearOf(w: Work): Int =
        w.subject.year.toIntOrNull()
            ?: Regex("""\b(19|20)\d{2}\b""").find(w.subject.subtitle)?.value?.toIntOrNull()
            ?: 0
}
