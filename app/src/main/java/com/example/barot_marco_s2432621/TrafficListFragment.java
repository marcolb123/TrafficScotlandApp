package com.example.barot_marco_s2432621;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.android.material.color.MaterialColors;

import java.util.List;

/** List of situation cards with pull-to-refresh and loading, empty and error states. */
public class TrafficListFragment extends Fragment {

    private TrafficViewModel viewModel;
    private SituationAdapter adapter;
    private final SituationAdapter.SkeletonAdapter skeletonAdapter = new SituationAdapter.SkeletonAdapter();

    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView recycler;
    private View stateView;
    private ImageView stateIcon;
    private TextView stateTitle;
    private TextView stateMessage;
    private Button stateButton;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_list, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(TrafficViewModel.class);

        swipeRefresh = view.findViewById(R.id.swipeRefresh);
        recycler = view.findViewById(R.id.recycler);
        stateView = view.findViewById(R.id.stateView);
        stateIcon = view.findViewById(R.id.stateIcon);
        stateTitle = view.findViewById(R.id.stateTitle);
        stateMessage = view.findViewById(R.id.stateMessage);
        stateButton = view.findViewById(R.id.stateButton);

        adapter = new SituationAdapter(s -> DetailsBottomSheet.show(getParentFragmentManager(), s));
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        recycler.setAdapter(adapter);

        swipeRefresh.setColorSchemeColors(MaterialColors.getColor(view, androidx.appcompat.R.attr.colorPrimary));
        swipeRefresh.setProgressBackgroundColorSchemeColor(
                MaterialColors.getColor(view, com.google.android.material.R.attr.colorSurfaceContainerHigh));
        swipeRefresh.setOnRefreshListener(viewModel::refresh);

        viewModel.getDisplayed().observe(getViewLifecycleOwner(), list -> render());
        viewModel.getLoading().observe(getViewLifecycleOwner(), loading -> render());
        viewModel.getError().observe(getViewLifecycleOwner(), error -> render());
    }

    private void render() {
        List<TrafficSituations> items = viewModel.getDisplayed().getValue();
        boolean loading = Boolean.TRUE.equals(viewModel.getLoading().getValue());
        String error = viewModel.getError().getValue();
        boolean hasData = viewModel.hasData();

        TrafficFilter.Criteria criteria = viewModel.getCriteria();
        adapter.setCentre(criteria.centreLat, criteria.centreLon);

        // Spinner only for refreshes; the first load uses skeleton cards instead
        swipeRefresh.setRefreshing(loading && hasData);

        if (!hasData && error == null) {
            showList(skeletonAdapter);
        } else if (!hasData) {
            showState(R.drawable.ic_cloud_off, getString(R.string.error_title), error,
                    getString(R.string.retry), v -> viewModel.refresh());
        } else if (items == null || items.isEmpty()) {
            String message = criteria.hasCentre()
                    ? getString(R.string.empty_near_me, (int) criteria.radiusKm)
                    : getString(R.string.empty_message);
            showState(R.drawable.ic_search_off, getString(R.string.empty_title), message,
                    getString(R.string.clear_filters), v -> ((MainActivity) requireActivity()).clearAllFilters());
        } else {
            boolean wasSkeleton = recycler.getAdapter() != adapter;
            showList(adapter);
            adapter.submitList(items, () -> {
                if (wasSkeleton) recycler.scrollToPosition(0);
            });
        }
    }

    private void showList(RecyclerView.Adapter<?> which) {
        stateView.setVisibility(View.GONE);
        recycler.setVisibility(View.VISIBLE);
        if (recycler.getAdapter() != which) recycler.setAdapter(which);
    }

    private void showState(int icon, String title, String message, String button, View.OnClickListener action) {
        recycler.setVisibility(View.GONE);
        stateView.setVisibility(View.VISIBLE);
        stateIcon.setImageResource(icon);
        stateTitle.setText(title);
        stateMessage.setText(message);
        stateButton.setText(button);
        stateButton.setOnClickListener(action);
    }

    /** Scrolls back to the top, e.g. after a new search. */
    public void scrollToTop() {
        if (recycler != null) recycler.scrollToPosition(0);
    }
}
