package com.harsh.shah.saavnmp3.utils

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.harsh.shah.saavnmp3.R

/**
 * Apple Music-style swipe action: swiping a song row to the right adds it to the
 * current playback queue instead of removing it from the list.
 */
object SwipeToQueueHelper {
    private val attachedHelpers = java.util.WeakHashMap<RecyclerView, ItemTouchHelper>()

    fun attach(recyclerView: RecyclerView, songIdAt: (position: Int) -> String?) {
        attachedHelpers.remove(recyclerView)?.attachToRecyclerView(null)
        val context = recyclerView.context
        val backgroundPaint = Paint().apply {
            color = ContextCompat.getColor(context, R.color.green)
            alpha = 210
        }
        val icon = ContextCompat.getDrawable(context, R.drawable.ic_queue_music)
        val iconSize = (28 * context.resources.displayMetrics.density).toInt()
        val iconMargin = (16 * context.resources.displayMetrics.density).toInt()

        val callback = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.RIGHT) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return
                val songId = songIdAt(position)
                if (songId.isNullOrBlank()) {
                    Toast.makeText(context, "This song cannot be queued", Toast.LENGTH_SHORT).show()
                } else {
                    MusicPlayerManager.addToQueue(songId)
                    Toast.makeText(context, "Added to queue", Toast.LENGTH_SHORT).show()
                }
                // The item stays in the list; restore the swiped row.
                recyclerView.adapter?.notifyItemChanged(position)
            }

            override fun onChildDraw(
                canvas: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean
            ) {
                val itemView: View = viewHolder.itemView
                if (actionState == ItemTouchHelper.ACTION_STATE_SWIPE && dX > 0) {
                    canvas.drawRect(
                        itemView.left.toFloat(),
                        itemView.top.toFloat(),
                        itemView.left + dX,
                        itemView.bottom.toFloat(),
                        backgroundPaint
                    )
                    icon?.let {
                        val top = itemView.top + (itemView.height - iconSize) / 2
                        val left = itemView.left + iconMargin
                        it.setBounds(left, top, left + iconSize, top + iconSize)
                        it.setTint(Color.WHITE)
                        it.draw(canvas)
                    }
                }
                super.onChildDraw(
                    canvas,
                    recyclerView,
                    viewHolder,
                    dX,
                    dY,
                    actionState,
                    isCurrentlyActive
                )
            }
        }

        val touchHelper = ItemTouchHelper(callback)
        touchHelper.attachToRecyclerView(recyclerView)
        attachedHelpers[recyclerView] = touchHelper
    }
}
