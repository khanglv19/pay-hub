package vn.banksim;

import java.time.LocalDate;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.banksim.BankProperties.Faults;

/** Trang của "ngân hàng": mở tài khoản, chỉnh lỗi, xem lệnh. Chỉ chạy trên máy của người demo nên không có đăng nhập. */
@Controller
class ConsoleController {

    private final Accounts accounts;
    private final Orders orders;
    private final Statements statements;
    private final FaultInjector faults;

    ConsoleController(Accounts accounts, Orders orders, Statements statements, FaultInjector faults) {
        this.accounts = accounts;
        this.orders = orders;
        this.statements = statements;
        this.faults = faults;
    }

    @GetMapping("/")
    String home(Model model) {
        LocalDate today = LocalDate.now(BankSimulatorApplication.VIETNAM);
        model.addAttribute("banks", Accounts.BANKS);
        model.addAttribute("accounts", accounts.list());
        model.addAttribute("orders", orders.latest(30));
        model.addAttribute("faults", faults.current());
        model.addAttribute("today", today);
        model.addAttribute("todayErrors", statements.errors(today));
        model.addAttribute("yesterdayErrors", statements.errors(today.minusDays(1)));
        return "console";
    }

    @PostMapping("/accounts")
    String openAccount(@RequestParam String bankCode, @RequestParam String holderName, @RequestParam String phone,
            RedirectAttributes redirect) {
        try {
            redirect.addFlashAttribute("opened", accounts.open(bankCode, holderName, phone.trim()));
        } catch (BankException e) {
            redirect.addFlashAttribute("error", "Kiểm tra lại họ tên và số điện thoại (10 chữ số, bắt đầu bằng 0).");
        }
        return "redirect:/";
    }

    @PostMapping("/faults")
    String changeFaults(@RequestParam int refuse, @RequestParam int timeout, @RequestParam int lostWebhook,
            @RequestParam int duplicateWebhook, @RequestParam int lateWebhook, @RequestParam int delayMillis,
            @RequestParam(defaultValue = "false") boolean statementErrors) {
        faults.change(new Faults(refuse, timeout, lostWebhook, duplicateWebhook, lateWebhook, delayMillis,
                statementErrors));
        return "redirect:/";
    }

    @GetMapping("/statements/{date}")
    ResponseEntity<String> statement(@PathVariable LocalDate date) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                .body(statements.csv(date));
    }
}
