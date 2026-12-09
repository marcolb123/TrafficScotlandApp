package com.example.barot_marco_s2432621;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.time.OffsetDateTime;

/** Cards for the list screen. */
public class SituationAdapter extends ListAdapter<TrafficSituations, SituationAdapter.Holder> {

    public interface OnClick {
        void onClick(TrafficSituations situation);
    }

    private final OnClick onClick;
    private Double centreLat;
    private Double centreLon;

    public SituationAdapter(OnClick onClick) {
        super(DIFF);
        this.onClick = onClick;
    }

    /** Sets the "Near me" centre so cards can show a distance; null hides it. */
    public void setCentre(Double lat, Double lon) {
        boolean changed = !java.util.Objects.equals(lat, centreLat) || !java.util.Objects.equals(lon, centreLon);
        centreLat = lat;
        centreLon = lon;
        if (changed) notifyItemRangeChanged(0, getItemCount());
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_situation, parent, false);
        return new Holder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        TrafficSituations s = getItem(position);
        Context c = h.itemView.getContext();

        h.accent.setBackgroundColor(SituationStyle.accent(c, s));
        SituationStyle.bindRoadBadge(h.roadBadge, s);
        h.typeIcon.setImageResource(SituationStyle.icon(s));
        h.typeIcon.setImageTintList(ColorStateList.valueOf(SituationStyle.accent(c, s)));
        h.typeText.setText(TrafficFormat.prettyType(s.getType(), s.getCategory()));

        String location = SituationStyle.locationLine(s);
        h.locationText.setVisibility(location.isEmpty() ? View.GONE : View.VISIBLE);
        h.locationText.setText(location);

        // Impact pill, or the category label when there is no impact data
        String impact = TrafficFormat.impact(s.getImpact());

        // Incident descriptions often just repeat the impact ("1 lane restricted Westbound"); skip those
        String description = s.getDescription() == null ? "" : s.getDescription();
        boolean repeatsImpact = !impact.isEmpty()
                && description.toLowerCase(java.util.Locale.ROOT).startsWith(impact.toLowerCase(java.util.Locale.ROOT));
        h.descriptionText.setVisibility(description.isEmpty() || repeatsImpact ? View.GONE : View.VISIBLE);
        h.descriptionText.setText(description);

        h.impactPill.setText(impact.isEmpty() ? SituationStyle.categoryLabel(c, s) : impact);
        h.impactPill.setBackgroundTintList(ColorStateList.valueOf(SituationStyle.container(c, s)));
        h.impactPill.setTextColor(SituationStyle.onContainer(c, s));

        String time = TrafficFormat.timeline(s.getStartDate(), s.getEndDate(), OffsetDateTime.now());
        h.timeText.setVisibility(time.isEmpty() ? View.INVISIBLE : View.VISIBLE);
        h.timeText.setText(time);

        if (centreLat != null && centreLon != null && !Double.isNaN(s.getLatitude())) {
            double km = TrafficFilter.distanceKm(centreLat, centreLon, s.getLatitude(), s.getLongitude());
            h.distanceText.setText(TrafficFormat.distance(km));
            h.distanceText.setVisibility(View.VISIBLE);
        } else {
            h.distanceText.setVisibility(View.GONE);
        }

        h.itemView.setOnClickListener(v -> onClick.onClick(s));
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final View accent;
        final TextView roadBadge, typeText, distanceText, locationText, descriptionText, impactPill, timeText;
        final ImageView typeIcon;

        Holder(View v) {
            super(v);
            accent = v.findViewById(R.id.accent);
            roadBadge = v.findViewById(R.id.roadBadge);
            typeIcon = v.findViewById(R.id.typeIcon);
            typeText = v.findViewById(R.id.typeText);
            distanceText = v.findViewById(R.id.distanceText);
            locationText = v.findViewById(R.id.locationText);
            descriptionText = v.findViewById(R.id.descriptionText);
            impactPill = v.findViewById(R.id.impactPill);
            timeText = v.findViewById(R.id.timeText);
        }
    }

    private static final DiffUtil.ItemCallback<TrafficSituations> DIFF = new DiffUtil.ItemCallback<TrafficSituations>() {
        @Override
        public boolean areItemsTheSame(@NonNull TrafficSituations a, @NonNull TrafficSituations b) {
            return a == b || (a.getId() != null && !a.getId().isEmpty() && a.getId().equals(b.getId())
                    && java.util.Objects.equals(a.getCategory(), b.getCategory()));
        }

        @android.annotation.SuppressLint("DiffUtilEquals") // identity is the intended check, see below
        @Override
        public boolean areContentsTheSame(@NonNull TrafficSituations a, @NonNull TrafficSituations b) {
            // Objects are replaced on every load, so identity means "unchanged"
            return a == b;
        }
    };

    /** Placeholder cards shown while the first load runs. */
    public static final class SkeletonAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private static final int COUNT = 6;

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_skeleton, parent, false);
            ObjectAnimator pulse = ObjectAnimator.ofFloat(v, View.ALPHA, 1f, 0.45f);
            pulse.setDuration(800);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(@NonNull View view) { pulse.start(); }
                @Override public void onViewDetachedFromWindow(@NonNull View view) { pulse.cancel(); }
            });
            return new RecyclerView.ViewHolder(v) {};
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {}

        @Override
        public int getItemCount() {
            return COUNT;
        }
    }
}
