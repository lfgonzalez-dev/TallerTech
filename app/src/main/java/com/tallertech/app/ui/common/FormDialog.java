package com.tallertech.app.ui.common;

import android.content.Context;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Diálogo de formulario sencillo con campos Material. El botón principal no cierra el diálogo:
 * el llamador valida, llama a {@link #busy} mientras espera y cierra con {@link #dismiss}.
 */
public final class FormDialog {
    public static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS;
    public static final int EMAIL = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
    public static final int PASSWORD = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    public static final int CODE = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS;

    private final Context context;
    private final LinearLayout container;
    private final List<TextInputLayout> fields = new ArrayList<>();
    private AlertDialog dialog;

    public FormDialog(Context context) {
        this.context = context;
        container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(20);
        container.setPadding(padding, dp(8), padding, 0);
    }

    public FormDialog field(String hint, int inputType, String initial) {
        TextInputLayout layout = new TextInputLayout(context);
        layout.setHint(hint);
        TextInputEditText input = new TextInputEditText(layout.getContext());
        input.setInputType(inputType);
        input.setSingleLine(true);
        if (initial != null) input.setText(initial);
        if ((inputType & InputType.TYPE_TEXT_VARIATION_PASSWORD) == InputType.TYPE_TEXT_VARIATION_PASSWORD) {
            layout.setEndIconMode(TextInputLayout.END_ICON_PASSWORD_TOGGLE);
            input.setSaveEnabled(false);
        }
        layout.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(8);
        container.addView(layout, params);
        fields.add(layout);
        return this;
    }

    public String value(int index) {
        CharSequence text = fields.get(index).getEditText().getText();
        return text == null ? "" : text.toString();
    }

    public void error(int index, String message) { fields.get(index).setError(message); }

    public void clearErrors() { for (TextInputLayout field : fields) field.setError(null); }

    public void show(String title, String message, String positive, Consumer<FormDialog> onSubmit) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context).setTitle(title).setView(container)
                .setNegativeButton("Cancelar", null).setPositiveButton(positive, null);
        if (message != null) builder.setMessage(message);
        dialog = builder.create();
        // Las contraseñas no quedan en los campos al cerrar.
        dialog.setOnDismissListener(d -> { for (TextInputLayout field : fields) {
            if (field.getEndIconMode() == TextInputLayout.END_ICON_PASSWORD_TOGGLE) field.getEditText().setText("");
        }});
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> { clearErrors(); onSubmit.accept(this); }));
        dialog.show();
    }

    public void busy(boolean busy) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!busy);
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(!busy);
        dialog.setCancelable(!busy);
    }

    public void dismiss() { if (dialog != null) dialog.dismiss(); }

    /** Mismas reglas que el servidor: 12 caracteres mínimo y 72 bytes UTF-8 máximo. */
    public static String passwordProblem(String password) {
        if (password.length() < 12) return "Usa al menos 12 caracteres";
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) return "Máximo 72 bytes";
        return null;
    }

    public static boolean validEmail(String email) {
        return android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches();
    }

    private int dp(int value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }
}
