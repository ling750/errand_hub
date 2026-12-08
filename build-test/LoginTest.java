import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.model.User;

public class LoginTest {
    public static void main(String[] args) {
        System.out.println("user.dir = " + System.getProperty("user.dir"));
        ErrandHubService svc = new ErrandHubService();
        User u = svc.login("huiling", "pass123");
        System.out.println("login huiling: " + (u == null ? "FAILED" : u.getName()));
        User y = svc.login("yihan", "pass123");
        System.out.println("login yihan: " + (y == null ? "FAILED" : y.getName()));
        System.out.println("open errands: " + svc.browseOpenErrands().length);
    }
}
