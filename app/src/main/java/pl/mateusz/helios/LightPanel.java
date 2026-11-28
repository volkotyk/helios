package pl.mateusz.helios;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

/**
 * Fork feature: the light panel behind a long press on a light tile, laid out to fit the 800 x 480 screen without a
 * scroll (WallPanel more-info style). Header: name, on/off, close. Body: vertical brightness and white temperature
 * sliders, quick colour buttons, and the light's own presets (effect_list). Each part shows only when LightControls
 * says the light supports it. Views only: every call goes through Host.send; a slider sends once, when the finger lifts.
 */
final class LightPanel {
    interface Host {
        EntityStates.Entity state();
        boolean live();
        /** Sends light.<service> with this data (may be null); null when it went out, else why it did not (nothing was sent). */
        String send(String service,JSONObject data);
    }
    private static final int WARM=0xFFFFB46B,COLD=0xFFD6E6FF;
    final Dialog dialog;
    private final Activity activity;
    private final Host host;
    private final Switch power;
    private final TextView brightnessLabel,temperatureLabel;
    private final VerticalSlider brightness,temperature;
    private final LinearLayout brightnessColumn,temperatureColumn,colorBlock,effectBlock,effectRow;
    private final View[] swatches=new View[LightControls.PRESET_HUES.length];
    private final List<Button> effectButtons=new ArrayList<>();
    private List<String> shownEffects=Collections.emptyList();
    private boolean applying,usable;
    private LightControls controls;

    LightPanel(Activity a,String label,Host host){
        this.activity=a;this.host=host;
        dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout column=Theme.dialogColumn(a,16);

        LinearLayout header=new LinearLayout(a);header.setOrientation(LinearLayout.HORIZONTAL);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=Theme.label(a,label,20,false);title.setSingleLine(true);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        power=new Switch(a);power.setText(I18n.t("Włączone"));power.setTextSize(18);power.setTextColor(Theme.current().text);
        power.setThumbTintList(ColorStateList.valueOf(Theme.current().accent));power.setSwitchPadding(Theme.dp(a,12));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-2,Theme.dp(a,56));pp.rightMargin=Theme.dp(a,16);header.addView(power,pp);
        power.setOnCheckedChangeListener((b,on)->{if(!applying)send(on?"turn_on":"turn_off",null);});
        Button close=Theme.button(a,I18n.t("Zamknij"),false,Theme.dp(a,17),Theme.dp(a,Theme.RADIUS));close.setOnClickListener(v->dialog.cancel());
        header.addView(close,new LinearLayout.LayoutParams(Theme.dp(a,128),Theme.dp(a,56)));
        column.addView(header);

        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,Theme.dp(a,316));bp.topMargin=Theme.dp(a,12);column.addView(body,bp);
        brightnessLabel=Theme.label(a,"",15,true);brightness=new VerticalSlider(a);brightness.setMax(99);
        brightnessColumn=sliderColumn(a,body,brightness,brightnessLabel);
        temperatureLabel=Theme.label(a,"",15,true);temperature=new VerticalSlider(a);temperature.setGradient(WARM,COLD);
        temperatureColumn=sliderColumn(a,body,temperature,temperatureLabel);
        VerticalSlider.Listener sliders=new VerticalSlider.Listener(){
            public void onMove(VerticalSlider s,int v){if(controls!=null)labels(s==brightness?v+1:-2,s==temperature?controls.minKelvin+v:-2);}
            public void onRelease(VerticalSlider s,int v){
                if(applying||controls==null)return;
                if(s==brightness)send("turn_on",LightControls.brightnessData(v+1));
                else send("turn_on",controls.temperatureData(controls.minKelvin+v));
            }
        };
        brightness.setListener(sliders);temperature.setListener(sliders);

        LinearLayout right=new LinearLayout(a);right.setOrientation(LinearLayout.VERTICAL);
        body.addView(right,new LinearLayout.LayoutParams(0,-1,1));
        colorBlock=new LinearLayout(a);colorBlock.setOrientation(LinearLayout.VERTICAL);right.addView(colorBlock);
        colorBlock.addView(Theme.label(a,I18n.t("Kolor"),15,true));
        int per=LightControls.PRESET_HUES.length/2;
        for(int r=0;r<2;r++){
            LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,Theme.dp(a,64));rp.topMargin=Theme.dp(a,8);colorBlock.addView(row,rp);
            for(int n=r*per;n<(r+1)*per;n++){
                final int hue=LightControls.PRESET_HUES[n];
                View sw=new View(a);sw.setClickable(true);sw.setOnClickListener(v->{if(!applying&&usable)send("turn_on",LightControls.hueData(hue));});
                LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,-1,1);if(n<(r+1)*per-1)sp.rightMargin=Theme.dp(a,8);
                row.addView(sw,sp);swatches[n]=sw;
            }
        }
        effectBlock=new LinearLayout(a);effectBlock.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,-2);ep.topMargin=Theme.dp(a,16);right.addView(effectBlock,ep);
        effectBlock.addView(Theme.label(a,I18n.t("Efekty"),15,true));
        effectRow=new LinearLayout(a);effectRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams er=new LinearLayout.LayoutParams(-1,Theme.dp(a,64));er.topMargin=Theme.dp(a,8);effectBlock.addView(effectRow,er);

        dialog.setContentView(column);dialog.setCanceledOnTouchOutside(true);
        if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        refresh();
    }
    void show(){
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(Theme.dp(activity,760),-2);
    }

    /** Re-reads the light; controls work only while HA is live and the light is known. */
    void refresh(){
        EntityStates.Entity e=host.state();
        controls=LightControls.of(e);
        usable=host.live()&&e!=null&&e.known();
        boolean on=e!=null&&"on".equals(e.state);
        applying=true;
        try{
            power.setChecked(on);power.setEnabled(usable);
            brightnessColumn.setVisibility(controls.brightness?View.VISIBLE:View.GONE);
            temperatureColumn.setVisibility(controls.temperature?View.VISIBLE:View.GONE);
            colorBlock.setVisibility(controls.color?View.VISIBLE:View.GONE);
            effectBlock.setVisibility(controls.effects.isEmpty()?View.GONE:View.VISIBLE);
            temperature.setMax(Math.max(1,controls.maxKelvin-controls.minKelvin));
            if(controls.brightnessPct>0)brightness.setValue(controls.brightnessPct-1);
            if(controls.kelvin>0)temperature.setValue(controls.kelvin-controls.minKelvin);
            brightness.setEnabled(usable);temperature.setEnabled(usable);
            labels(brightness.dragging()?-2:controls.brightnessPct,temperature.dragging()?-2:controls.kelvin);
            int picked=controls.presetIndex();
            for(int n=0;n<swatches.length;n++){
                int fill=Color.HSVToColor(new float[]{LightControls.PRESET_HUES[n],1f,1f});
                swatches[n].setBackground(n==picked?Theme.card(fill,Theme.current().text,Theme.dp(activity,4),Theme.dp(activity,14)):Theme.card(fill,Theme.dp(activity,14)));
                swatches[n].setEnabled(usable);swatches[n].setAlpha(usable?1f:.4f);
            }
            effects();
        }finally{applying=false;}
    }

    /** Rebuilds the preset buttons when the light's list changes; marks the active one. "off" reads as "no effect". */
    private void effects(){
        if(!controls.effects.equals(shownEffects)){
            shownEffects=controls.effects;effectRow.removeAllViews();effectButtons.clear();
            for(int n=0;n<shownEffects.size();n++){
                final String name=shownEffects.get(n);
                Button b=Theme.button(activity,"off".equalsIgnoreCase(name)?I18n.t("Bez efektu"):name,false,Theme.dp(activity,16),Theme.dp(activity,Theme.RADIUS));
                b.setSingleLine(true);
                b.setOnClickListener(v->{if(applying||!usable||controls==null)return;JSONObject d=controls.effectData(name);if(d!=null)send("turn_on",d);});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(n<shownEffects.size()-1)lp.rightMargin=Theme.dp(activity,8);
                effectRow.addView(b,lp);effectButtons.add(b);
            }
        }
        Theme t=Theme.current();
        for(int n=0;n<effectButtons.size();n++){
            Button b=effectButtons.get(n);boolean active=controls.active(shownEffects.get(n));
            b.setBackground(Theme.card(active?t.accent:t.raised,Theme.dp(activity,Theme.RADIUS)));b.setTextColor(active?t.onColor(t.accent):t.text);
            b.setEnabled(usable);b.setAlpha(usable?1f:.4f);
        }
    }

    /** Slider captions; -1 shows a dash, -2 leaves the caption as it is (the finger owns it). */
    private void labels(int pct,int kelvin){
        if(pct!=-2)brightnessLabel.setText(I18n.t("Jasność: ").trim()+"\n"+(pct>0?pct+"%":"—"));
        if(kelvin!=-2)temperatureLabel.setText(I18n.t("Temperatura bieli: ").trim()+"\n"+(kelvin>0?kelvin+" K":"—"));
    }
    private static LinearLayout sliderColumn(Activity a,LinearLayout body,VerticalSlider slider,TextView label){
        LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(Theme.dp(a,88),0,1);c.addView(slider,sp);
        label.setGravity(Gravity.CENTER);label.setMaxLines(3);c.addView(label,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(Theme.dp(a,128),-1);cp.rightMargin=Theme.dp(a,12);body.addView(c,cp);
        return c;
    }
    private void send(String service,JSONObject data){
        String why=host.send(service,data);
        if(why!=null){Toast.makeText(dialog.getContext(),why,Toast.LENGTH_SHORT).show();refresh();}
    }
}
