package io.vela.client;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.Intent;
import android.content.res.AssetManager;
import android.view.*;
import android.widget.ImageView;
import java.io.File;
import static io.vela.client.LayoutTest.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(application=App.class,sdk=34,qualifiers="ru-w400dp-h840dp-xhdpi",manifest=Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SupportCardTest {
    @Test public void opensOnlyOnTapWithPublicUrl()throws Exception{
        App app=(App)RuntimeEnvironment.getApplication();VaultAuditTest.settle(app);
        var c=Robolectric.buildActivity(Main.class).setup();
        Main ui=c.get();idleHome();
        String apk=new File(System.getProperty("vela.apk")).getAbsolutePath();
        AssetManager.class.getMethod("addAssetPath",String.class).invoke(ui.getAssets(),apk);
        ui.settings();idleHome();
        View root=ui.findViewById(android.R.id.content);
        assertNull(labeled(root,"Кормить разраба"));
        tap(root,"О приложении");idleHome();
        View sheet=dialogBody();View card=labeled(sheet,"Кормить разраба");
        assertNotNull(card);
        while(!(card instanceof SupportCard))card=(View)card.getParent();
        assertNotNull(((ImageView)((SupportCard)card).getChildAt(0)).getDrawable());
        new LayoutTest().view("About317",sheet,800,1620);
        assertNull(Shadows.shadowOf(ui).getNextStartedActivity());
        assertTrue(card.performClick());idleHome();
        Intent intent=Shadows.shadowOf(ui).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW,intent.getAction());
        assertEquals("https://t.me/velaclient",intent.getDataString());
        assertNull(intent.getExtras());assertNull(intent.getClipData());
        assertNull(Shadows.shadowOf(ui).getNextStartedActivity());assertTrue(app.privateMode());
        latest().dismiss();idleHome();c.pause().stop().destroy();
    }
}
