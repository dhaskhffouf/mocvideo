package app.mocvideo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Nhận phản hồi từ trình cài đặt của Android. */
public class UpdateReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Android yêu cầu người dùng xác nhận cài đặt
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(confirm);
            }
        } else if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED) {
            String reason = status == PackageInstaller.STATUS_FAILURE_CONFLICT
                    ? "Bản mới ký bằng khóa khác bản đang cài."
                    : String.valueOf(intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            Toast.makeText(context, "Không cài được bản mới. " + reason, Toast.LENGTH_LONG).show();
        }
    }
}
