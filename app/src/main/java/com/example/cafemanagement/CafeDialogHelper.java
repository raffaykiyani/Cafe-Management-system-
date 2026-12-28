package com.example.cafemanagement;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

/**
 * Shared builder for luxury, theme-matched forms, inputs, dropdowns, and dialogs
 * across all Staff and Administrator screens.
 */
public final class CafeDialogHelper {

    private CafeDialogHelper() {}

    public static LinearLayout createFormContainer(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        LinearLayout layout = new LinearLayout(ctx);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding((int) (20 * d), (int) (10 * d), (int) (20 * d), (int) (4 * d));
        return layout;
    }

    public static void addLabel(Context ctx, LinearLayout parent, String text) {
        float d = ctx.getResources().getDisplayMetrics().density;
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setLetterSpacing(0.08f);
        tv.setTextColor(Color.parseColor("#9E8E82"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (10 * d);
        lp.bottomMargin = (int) (4 * d);
        tv.setLayoutParams(lp);
        parent.addView(tv);
    }

    public static EditText addInput(
            Context ctx, LinearLayout parent, String label, String hint, String initial, int inputType
    ) {
        if (label != null && !label.isEmpty()) {
            addLabel(ctx, parent, label);
        }
        float d = ctx.getResources().getDisplayMetrics().density;
        EditText edt = new EditText(ctx);
        edt.setHint(hint);
        edt.setInputType(inputType);
        edt.setSingleLine(true);
        edt.setTextColor(Color.parseColor("#E8DFD5"));
        edt.setHintTextColor(Color.parseColor("#9E8E82"));
        edt.setTextSize(14f);
        edt.setBackgroundResource(R.drawable.bg_cafe_input);
        edt.setPadding((int) (14 * d), (int) (11 * d), (int) (14 * d), (int) (11 * d));
        if (initial != null) {
            edt.setText(initial);
            edt.setSelection(initial.length());
        }
        parent.addView(edt);
        return edt;
    }

    public static Spinner addSpinner(
            Context ctx, LinearLayout parent, String label, String[] options, String current
    ) {
        if (label != null && !label.isEmpty()) {
            addLabel(ctx, parent, label);
        }
        float d = ctx.getResources().getDisplayMetrics().density;
        Spinner sp = new Spinner(ctx);
        sp.setBackgroundResource(R.drawable.bg_cafe_input);
        sp.setMinimumHeight((int) (44 * d));
        ArrayAdapter<String> ad = new ArrayAdapter<>(ctx, R.layout.item_cafe_spinner, options);
        ad.setDropDownViewResource(R.layout.item_cafe_spinner_dropdown);
        sp.setAdapter(ad);
        if (current != null) {
            for (int i = 0; i < options.length; i++) {
                if (options[i].equalsIgnoreCase(current)) {
                    sp.setSelection(i);
                    break;
                }
            }
        }
        parent.addView(sp);
        return sp;
    }

    public static void styleSpinner(Context ctx, Spinner sp, String[] options) {
        sp.setBackgroundResource(R.drawable.bg_cafe_input);
        ArrayAdapter<String> ad = new ArrayAdapter<>(ctx, R.layout.item_cafe_spinner, options);
        ad.setDropDownViewResource(R.layout.item_cafe_spinner_dropdown);
        sp.setAdapter(ad);
    }

    public static AlertDialog showStyled(AlertDialog dialog) {
        return showStyled(dialog, false);
    }

    public static AlertDialog showStyled(AlertDialog dialog, boolean destructive) {
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawableResource(R.drawable.bg_cafe_dialog);
        }
        Button pos = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (pos != null) {
            pos.setTextColor(Color.parseColor(destructive ? "#C94A4A" : "#C88A4B"));
            pos.setTypeface(null, Typeface.BOLD);
            pos.setAllCaps(false);
        }
        Button neg = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (neg != null) {
            neg.setTextColor(Color.parseColor("#9E8E82"));
            neg.setAllCaps(false);
        }
        Button neu = dialog.getButton(AlertDialog.BUTTON_NEUTRAL);
        if (neu != null) {
            neu.setTextColor(Color.parseColor("#C88A4B"));
            neu.setAllCaps(false);
        }
        View titleView = dialog.findViewById(androidx.appcompat.R.id.alertTitle);
        if (titleView instanceof TextView) {
            ((TextView) titleView).setTextColor(Color.parseColor("#E8DFD5"));
            ((TextView) titleView).setTypeface(null, Typeface.BOLD);
        }
        return dialog;
    }
}
