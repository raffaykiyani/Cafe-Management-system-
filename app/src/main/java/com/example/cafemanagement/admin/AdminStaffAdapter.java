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

import java.util.List;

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

    public AdminStaffAdapter(List<AdminModels.StaffMember> items, Listener listener) {
        this.items = items;
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_staff, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AdminModels.StaffMember s = items.get(position);
        h.txtName.setText(s.name.isEmpty() ? "Unnamed Staff" : s.name);
        h.txtEmail.setText(s.email);
        h.txtMeta.setText(s.role + " • " + (s.shift.isEmpty() ? "Morning" : s.shift) + " Shift");

        if (!s.approved) {
            h.txtStatus.setText("Pending");
            h.txtStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E58B32")));
            h.btnToggle.setText("Approve");
        } else if (s.active) {
            h.txtStatus.setText("Active");
            h.txtStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#638B48")));
            h.btnToggle.setText("Deactivate");
        } else {
            h.txtStatus.setText("Inactive");
            h.txtStatus.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#B33A32")));
            h.btnToggle.setText("Activate");
        }

        h.itemView.setOnClickListener(v -> listener.onViewDetails(s));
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
            btnToggle = v.findViewById(R.id.btnStaffApproveToggle);
            btnEdit = v.findViewById(R.id.btnStaffEdit);
            btnResetPw = v.findViewById(R.id.btnStaffResetPw);
            btnDelete = v.findViewById(R.id.btnStaffDelete);
        }
    }
}
