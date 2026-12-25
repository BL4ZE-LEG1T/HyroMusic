

package hyro.music.bish4l.models

import com.music.innertube.models.YTItem
import hyro.music.bish4l.db.entities.LocalItem

data class SimilarRecommendation(
    val title: LocalItem,
    val items: List<YTItem>,
)
