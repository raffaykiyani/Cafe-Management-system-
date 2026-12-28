package com.example.cafemanagement.admin;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.cafemanagement.R;
import com.example.cafemanagement.motion.CardFlipHelper;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AdminStaffAdapter extends RecyclerView.Adapter<AdminStaffAdapter.VH> {

    public interface Listener {
        void onViewDetails(AdminModels.StaffMember staff);
        void onApproveOrToggle(AdminModels.StaffMember staff);
        void onEdit(AdminModels.StaffMember staff);
        void onResetPassword(AdminModels.StaffMember staff);
        void onDelete(AdminModels.StaffMember staff);
    }

    private final List<AdminModels.StaffMember> items;
    private final Listener listener;
    private final Set<String> flippedUids = new HashSet<>();

    public AdminStaffAdapter(List<AdminModels.StaffMember> items, Listener listener) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_staff, parent, false);
        CardFlipHelper.attachMicroTilt(v);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AdminModels.StaffMember s = items.get(position);
        h.txtName.setText(s.name.isEmpty() ? "Unnamed Staff" : s.name);
        h.txtEmail.setText(s.email);
        h.txtMeta.setText(s.role + " • " + (s.shift.isEmpty() ? "Morning" : s.shift) + " Shift");
        if (h.txtPhoneSummary != null) {
            h.txtPhoneSummary.setText("Phone: " + (s.phone == null || s.phone.isEmpty() ? "N/A" : s.phone));
        }

        if (!s.approved) {
            h.txtStatus.setText("Pending");
            h.txtStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D97724")));
            h.btnToggle.setText("Approve");
        } else if (s.active) {
            h.txtStatus.setText("Active");
            h.txtStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#4E8D6A")));
            h.btnToggle.setText("Deactivate");
        } else {
            h.txtStatus.setText("Inactive");
            h.txtStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#C94A4A")));
            h.btnToggle.setText("Activate");
        }

        boolean isBack = flippedUids.contains(s.uid);
        h.itemView.setRotationY(0f);
        h.layoutFront.setVisibility(isBack ? View.GONE : View.VISIBLE);
        h.layoutBack.setVisibility(isBack ? View.VISIBLE : View.GONE);

        View.OnClickListener toggleFlip = v -> {
            boolean nextBack = !flippedUids.contains(s.uid);
            if (nextBack) {
                flippedUids.add(s.uid);
            } else {
                flippedUids.remove(s.uid);
            }
            CardFlipHelper.flip(h.itemView, h.layoutFront, h.layoutBack, nextBack);
        };

        h.itemView.setOnClickListener(toggleFlip);
        if (h.btnFlipToActions != null) h.btnFlipToActions.setOnClickListener(toggleFlip);
        if (h.btnFlipToDetails != null) h.btnFlipToDetails.setOnClickListener(toggleFlip);
        if (h.btnViewFullDetails != null) h.btnViewFullDetails.setOnClickListener(v -> listener.onViewDetails(s));

        h.btnToggle.setOnClickListener(v -> listener.onApproveOrToggle(s));
        h.btnEdit.setOnClickListener(v -> listener.onEdit(s));
        h.btnResetPw.setOnClickListener(v -> listener.onResetPassword(s));
        h.btnDelete.setOnClickListener(v -> listener.onDelete(s));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView txtName;
        final TextView txtEmail;
        final TextView txtMeta;
        final TextView txtStatus;
        final TextView txtPhoneSummary;
        final View layoutFront;
        final View layoutBack;
        final View btnFlipToActions;
        final View btnFlipToDetails;
        final View btnViewFullDetails;
        final Button btnToggle;
        final Button btnEdit;
        final Button btnResetPw;
        final Button btnDelete;

        VH(@NonNull View v) {
            super(v);
            txtName = v.findViewById(R.id.txtStaffName);
            txtEmail = v.findViewById(R.id.txtStaffEmail);
            txtMeta = v.findViewById(R.id.txtStaffMeta);
            txtStatus = v.findViewById(R.id.txtStaffStatusBadge);
            txtPhoneSummary = v.findViewById(R.id.txtStaffPhoneSummary);
            layoutFront = v.findViewById(R.id.layoutStaffFront);
            layoutBack = v.findViewById(R.id.layoutStaffBack);
            btnFlipToActions = v.findViewById(R.id.btnStaffFlipToActions);
            btnFlipToDetails = v.findViewById(R.id.btnStaffFlipToDetails);
            btnViewFullDetails = v.findViewById(R.id.btnStaffViewFullDetails);
            btnToggle = v.findViewById(R.id.btnStaffApproveToggle);
            btnEdit = v.findViewById(R.id.btnStaffEdit);
            btnResetPw = v.findViewById(R.id.btnStaffResetPw);
            btnDelete = v.findViewById(R.id.btnStaffDelete);
        }
    }
}
