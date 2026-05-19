package ro.simona.trailvision.model

data class SimplePoint(
    val lat: Double,
    val lng: Double
)

data class SavedTrack(
    val id: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val points: List<SimplePoint>
)
