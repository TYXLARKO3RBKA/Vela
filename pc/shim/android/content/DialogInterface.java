package android.content;

public interface DialogInterface {
    interface OnDismissListener {void onDismiss(DialogInterface d);}
    interface OnShowListener {void onShow(DialogInterface d);}
    interface OnClickListener {void onClick(DialogInterface d,int which);}
    interface OnCancelListener {void onCancel(DialogInterface d);}
    void dismiss();
    void cancel();
}
