package com.example.proto_ged104;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import com.example.proto_ged104.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Each tab is a top-level destination, so the action bar does not show a back arrow.
        AppBarConfiguration appBarConfiguration = new AppBarConfiguration.Builder(
                R.id.navigation_home, R.id.navigation_dashboard, R.id.navigation_notifications,
                R.id.navigation_contacts)
                .build();
        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
        NavigationUI.setupActionBarWithNavController(this, navController, appBarConfiguration);

        binding.navView.setItems(new BubbleBottomBar.Item[]{
                new BubbleBottomBar.Item(R.id.navigation_home, R.drawable.ic_home_black_24dp, getString(R.string.title_home)),
                new BubbleBottomBar.Item(R.id.navigation_dashboard, R.drawable.ic_dashboard_black_24dp, getString(R.string.title_dashboard)),
                new BubbleBottomBar.Item(R.id.navigation_notifications, R.drawable.ic_notifications_black_24dp, getString(R.string.title_notifications)),
                new BubbleBottomBar.Item(R.id.navigation_contacts, R.drawable.ic_groups_black_24dp, getString(R.string.title_contacts))
        });
        binding.navView.setOnItemSelectedListener(this::openDestination);
        navController.addOnDestinationChangedListener((controller, destination, arguments) ->
                binding.navView.setSelectedItemId(destination.getId()));
    }

    /** Opens a tab without stacking another copy of it. */
    private void openDestination(int itemId) {
        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
        if (navController.getCurrentDestination() != null
                && navController.getCurrentDestination().getId() == itemId) {
            return;
        }
        NavOptions options = new NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setRestoreState(true)
                .setPopUpTo(navController.getGraph().getStartDestinationId(), false, true)
                .build();
        navController.navigate(itemId, null, options);
    }

}