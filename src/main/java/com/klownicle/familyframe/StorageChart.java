package com.klownicle.familyframe;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Same-volume byte chart. Labels live in accessible sibling text views. */
final class StorageChart extends View {
    private long photos,other,free,total;
    StorageChart(Context context){super(context);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void values(long total,long available,long promoted,long staging){if(!DisplayText.coherentStorage(total,available,promoted,staging)){this.total=0;this.photos=this.free=this.other=0;}else{this.total=total;this.photos=promoted+staging;this.free=available;this.other=total-free-photos;}invalidate();}
    @Override protected void onDraw(Canvas canvas){super.onDraw(canvas);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);RectF track=new RectF(0,0,getWidth(),getHeight());paint.setColor(FrameUi.RAIL);canvas.drawRoundRect(track,12,12,paint);if(total<=0||photos+free>total)return;
        canvas.save();Path clip=new Path();clip.addRoundRect(track,12,12,Path.Direction.CW);canvas.clipPath(clip);float x=0;long[] values={photos,other,free};int[] colors={FrameUi.ACCENT,0xFF78928D,0xFF344B48};
        for(int i=0;i<values.length;i++){float width=(float)((double)values[i]/total*getWidth());paint.setColor(colors[i]);canvas.drawRect(x,0,x+width,getHeight(),paint);x+=width;}canvas.restore();
    }
}
