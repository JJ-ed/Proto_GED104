package com.example.proto_ged104;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.example.proto_ged104.databinding.ActivityMainBinding;
import com.example.proto_ged104.ui.contacts.ContactsFragment;
import com.example.proto_ged104.ui.home.HomeFragment;
import com.example.proto_ged104.ui.maps.MapsFragment;
import com.example.proto_ged104.ui.notifications.NotificationsFragment;

public class MainActivity extends AppCompatActivity {

    private static final String KEY_TAB = "current_tab";

    private ActivityMainBinding binding;
    private WaveHeaderDrawable waveHeader;
    /** Status bar height, used to keep the menu button below it. */
    private int statusBarInset;
    /** True while the Maps tab is showing and the map fills the screen. */
    private boolean mapsChrome;
    /** Tab currently shown in the page container. */
    private int currentTabId = R.id.navigation_home;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        // Drop the header below the status bar. Leave the bottom inset alone so the bubble bar stays put.
        ViewCompat.setOnApplyWindowInsetsListener(binding.container, (view, windowInsets) -> {
            statusBarInset = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            applyScreenChrome(mapsChrome);
            return windowInsets;
        });
        // Blue wave under the profile. The straight top grows with the status bar; the wave stays at the bottom.
        waveHeader = new WaveHeaderDrawable(
                ContextCompat.getColor(this, R.color.bar_blue),
                getResources().getDimension(R.dimen.menu_header_wave));
        binding.menuHeader.setBackground(waveHeader);
        // Keep the blue menu header under the status bar, and the profile below it.
        int menuHeaderPaddingTop = binding.menuHeader.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(binding.menuHeader, (view, windowInsets) -> {
            int top = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            view.setPadding(view.getPaddingLeft(), menuHeaderPaddingTop + top, view.getPaddingRight(), view.getPaddingBottom());
            return windowInsets;
        });

        binding.buttonMenu.setOnClickListener(v -> toggleMenu());

        binding.navView.setItems(new BubbleBottomBar.Item[]{
                new BubbleBottomBar.Item(R.id.navigation_home, R.drawable.ic_home_black_24dp, getString(R.string.title_home)),
                new BubbleBottomBar.Item(R.id.navigation_maps, R.drawable.ic_place_black_24dp, getString(R.string.title_maps)),
                new BubbleBottomBar.Item(R.id.navigation_notifications, R.drawable.ic_notifications_black_24dp, getString(R.string.title_notifications)),
                new BubbleBottomBar.Item(R.id.navigation_contacts, R.drawable.ic_groups_black_24dp, getString(R.string.title_contacts))
        });
        binding.navView.setOnItemSelectedListener(this::openDestination);
        if (savedInstanceState == null) {
            showTab(R.id.navigation_home);
        } else {
            currentTabId = savedInstanceState.getInt(KEY_TAB, R.id.navigation_home);
            binding.navView.setSelectedItemId(currentTabId);
            applyScreenChrome(currentTabId == R.id.navigation_maps);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(KEY_TAB, currentTabId);
    }

    /**
     * On Maps the page fills the screen and the white chrome drops away.
     * Other tabs keep the white screen, with the page between the menu button and the bar.
     */
    private void applyScreenChrome(boolean maps) {
        mapsChrome = maps;
        int screenColor = maps ? Color.TRANSPARENT : ContextCompat.getColor(this, R.color.nav_screen);
        binding.container.setBackgroundColor(screenColor);
        binding.container.setPadding(0, maps ? 0 : statusBarInset, 0, 0);
        getWindow().setStatusBarColor(screenColor);

        View navHost = findViewById(R.id.nav_host_fragment_activity_main);
        ConstraintLayout.LayoutParams navParams = (ConstraintLayout.LayoutParams) navHost.getLayoutParams();
        if (maps) {
            navParams.topToTop = ConstraintLayout.LayoutParams.PARENT_ID;
            navParams.topToBottom = ConstraintLayout.LayoutParams.UNSET;
            navParams.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID;
            navParams.bottomToTop = ConstraintLayout.LayoutParams.UNSET;
            navParams.topMargin = 0;
        } else {
            navParams.topToTop = ConstraintLayout.LayoutParams.UNSET;
            navParams.topToBottom = R.id.button_menu;
            navParams.bottomToBottom = ConstraintLayout.LayoutParams.UNSET;
            navParams.bottomToTop = R.id.nav_view;
            navParams.topMargin = dp(8);
        }
        navHost.setLayoutParams(navParams);

        ConstraintLayout.LayoutParams menuParams =
                (ConstraintLayout.LayoutParams) binding.buttonMenu.getLayoutParams();
        menuParams.topMargin = maps ? statusBarInset + dp(8) : dp(8);
        binding.buttonMenu.setLayoutParams(menuParams);
    }

    /** Converts dp to pixels for layout margins that change with the Maps tab. */
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        if (waveHeader != null) {
            waveHeader.stop();
        }
        super.onDestroy();
    }

    /** Opens the side menu, or closes it when it is already showing. */
    private void toggleMenu() {
        // Start the wave on the press, for both opening and closing.
        waveHeader.play();
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START)) {
            binding.drawerLayout.closeDrawer(GravityCompat.START);
            return;
        }
        binding.drawerLayout.openDrawer(GravityCompat.START);
    }

    /** Opens a tab without stacking another copy of it. */
    private void openDestination(int itemId) {
        if (itemId == currentTabId) {
            return;
        }
        showTab(itemId);
    }

    /**
     * Shows one tab and hides the others.
     * Hidden pages stay attached, so the map does not reload when Maps is opened again.
     */
    private void showTab(int itemId) {
        FragmentManager fragmentManager = getSupportFragmentManager();
        String tag = tagFor(itemId);
        Fragment target = fragmentManager.findFragmentByTag(tag);
        FragmentTransaction transaction = fragmentManager.beginTransaction();
        transaction.setReorderingAllowed(true);
        for (Fragment fragment : fragmentManager.getFragments()) {
            if (fragment != null && fragment.isAdded()) {
                transaction.hide(fragment);
            }
        }
        if (target == null) {
            transaction.add(R.id.nav_host_fragment_activity_main, createFragment(itemId), tag);
        } else {
            transaction.show(target);
        }
        transaction.commit();
        currentTabId = itemId;
        binding.navView.setSelectedItemId(itemId);
        applyScreenChrome(itemId == R.id.navigation_maps);
    }

    /** Builds the fragment for a bottom-bar destination. */
    private Fragment createFragment(int itemId) {
        if (itemId == R.id.navigation_maps) {
            return new MapsFragment();
        }
        if (itemId == R.id.navigation_notifications) {
            return new NotificationsFragment();
        }
        if (itemId == R.id.navigation_contacts) {
            return new ContactsFragment();
        }
        return new HomeFragment();
    }

    /** Stable tag so a tab can be found again after it has been hidden. */
    private String tagFor(int itemId) {
        return "tab_" + itemId;
    }

}
