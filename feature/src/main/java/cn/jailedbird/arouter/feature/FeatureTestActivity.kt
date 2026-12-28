package cn.jailedbird.arouter.feature

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.alibaba.android.arouter.facade.annotation.Autowired
import com.alibaba.android.arouter.facade.annotation.Route
import com.alibaba.android.arouter.launcher.ARouter

@Route(path = "/feature/test")
class FeatureTestActivity : AppCompatActivity() {

    @Autowired
    var from: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_feature_test)
        ARouter.getInstance().inject(this)

        findViewById<TextView>(R.id.feature_route_result).text =
            "Feature module route OK\nfrom=$from"

        findViewById<Button>(R.id.feature_back).setOnClickListener {
            finish()
        }
    }
}
