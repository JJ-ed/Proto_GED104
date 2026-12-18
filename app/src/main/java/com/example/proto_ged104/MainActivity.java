package com.example.proto_ged104;

import android.os.Bundle;
import android.view.MotionEvent;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;

import com.example.proto_ged104.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        // Drop the header below the status bar. Leave the bottom inset alone so the bubble bar stays put.
        ViewCompat.setOnApplyWindowInsetsListener(binding.container, (view, windowInsets) -> {
            int top = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            view.setPadding(0, top, 0, 0);
            return windowInsets;
        });
        // Keep the blue menu header under the status bar, and the profile below it.
        int menuHeaderPaddingTop = binding.menuHeader.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(binding.menuHeader, (view, windowInsets) -> {
            int top = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            view.setPadding(view.getPaddingLeft(), menuHeaderPaddingTop + top, view.getPaddingRight(), view.getPaddingBottom());
            return windowInsets;
        });

        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
        binding.buttonMenu.setOnClickListener(v -> toggleMenu());
        binding.buttonMenu.setOnHoverListener((view, event) -> {
            int action = event.getAction();
            if (action == MotionEvent.ACTION_HOVER_ENTER) {
                enlargeMenuButton(true);
            } else if (action == MotionEvent.ACTION_HOVER_EXIT) {
                enlargeMenuButton(false);
            }
            return false;
        });

        binding.navView.setItems(new BubbleBottomBar.Item[]{
                new BubbleBottomBar.Item(R.id.navigation_home, R.drawable.ic_home_black_24dp, getString(R.string.title_home)),
                new BubbleBottomBar.Item(R.id.navigation_maps, R.drawable.ic_place_black_24dp, getString(R.string.title_maps)),
                new BubbleBottomBar.Item(R.id.navigation_notifications, R.drawable.ic_notifications_black_24dp, getString(R.string.title_notifications)),
                new BubbleBottomBar.Item(R.id.navigation_contacts, R.drawable.ic_groups_black_24dp, getString(R.string.title_contacts))
        });
        binding.navView.setOnItemSelectedListener(this::openDestination);
        navController.addOnDestinationChangedListener((controller, destination, arguments) ->
                binding.navView.setSelectedItemId(destination.getId()));
    }

    /** Grows the menu button while a pointer is over it, then settles back. */
    private void enlargeMenuButton(boolean enlarged) {
        float scale = enlarged ? 1.15f : 1f;
        binding.buttonMenu.animate()
                .scaleX(scale)
                .scaleY(scale)
                .setDuration(180L)
                .start();
    }

    /** Opens the side menu, or closes it when it is already showing. */
    private void toggleMenu() {
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }
        binding.drawerLayout.openDrawer(GravityCompat.START);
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