package vn.payhub.payment.internal;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.payhub.identity.UserDirectory;
import vn.payhub.identity.UserInfo;
import vn.payhub.ledger.Ledger;
import vn.payhub.shared.ApiException;
import vn.payhub.shared.Money;
import vn.payhub.shared.PayHubProperties;
import vn.payhub.shared.PhoneNumber;
import vn.payhub.shared.RateLimiter;

@Service
@Transactional(readOnly = true)
class PaymentQueries {

    record WalletView(Money balance, Money monthlyUsed, Money monthlyLimit, boolean locked) {
    }

    /** @param movedToday tổng chuyển và rút hôm nay, tính từ lần xác thực tăng cường gần nhất */
    record LimitsView(Money monthlyUsed, Money monthlyLimit, Money movedToday, long stepUpSingle, long stepUpDaily,
            long stepUpNewDevice, long transferMin, long bankMin, long bankMax) {
    }

    record RecipientView(String phone, String maskedName) {
    }

    /** @param next giá trị {@code before} cho trang sau, null nếu đã hết */
    record TransactionPage(List<TransactionView> items, Long next) {
    }

    private final Ledger ledger;
    private final MonthlyLimit monthlyLimit;
    private final UserDirectory users;
    private final TransactionRepository transactions;
    private final RateLimiter rateLimiter;
    private final StepUpPolicy stepUp;
    private final PayHubProperties properties;

    PaymentQueries(Ledger ledger, MonthlyLimit monthlyLimit, UserDirectory users, TransactionRepository transactions,
            RateLimiter rateLimiter, StepUpPolicy stepUp, PayHubProperties properties) {
        this.ledger = ledger;
        this.monthlyLimit = monthlyLimit;
        this.users = users;
        this.transactions = transactions;
        this.rateLimiter = rateLimiter;
        this.stepUp = stepUp;
        this.properties = properties;
    }

    public WalletView wallet(long userId) {
        return new WalletView(ledger.walletBalance(userId), monthlyLimit.used(userId), monthlyLimit.limit(),
                ledger.isWalletLocked(userId));
    }

    public LimitsView limits(long userId) {
        PayHubProperties.StepUp rules = properties.stepUp();
        return new LimitsView(monthlyLimit.used(userId), monthlyLimit.limit(), stepUp.movedToday(userId),
                rules.singleAmount(), rules.dailyAmount(), rules.newDeviceAmount(), properties.transfer().minAmount(),
                properties.bankTransfer().minAmount(), properties.bankTransfer().maxAmount());
    }

    /** Tên bị che bớt và số lần tra bị giới hạn, để không ai quét được danh bạ khách hàng. */
    public RecipientView recipient(long userId, String rawPhone) {
        String phone = PhoneNumber.normalize(rawPhone);
        rateLimiter.check("recipient:" + userId, 30, Duration.ofMinutes(5));
        UserInfo user = users.findActiveByPhone(phone).orElseThrow(TransferService::receiverNotFound);
        return new RecipientView(phone, maskName(user.fullName()));
    }

    public TransactionPage history(long userId, Long before, int size) {
        List<Transaction> found = new ArrayList<>(transactions.findPage(userId, before == null ? Long.MAX_VALUE : before,
                Limit.of(size + 1)));
        Long next = null;
        if (found.size() > size) {
            found.removeLast();
            next = found.getLast().id();
        }
        return new TransactionPage(found.stream().map(transaction -> transaction.viewedBy(userId)).toList(), next);
    }

    public TransactionView transaction(long userId, String reference) {
        return transactions.findOwn(userId, reference)
                .orElseThrow(() -> ApiException.notFound("TRANSACTION_NOT_FOUND", "Không tìm thấy giao dịch."))
                .viewedBy(userId);
    }

    /** "TRẦN THỊ BÌNH" thành "T*** T** BÌNH": đủ để người chuyển nhận ra, không đủ để biết họ tên. */
    static String maskName(String fullName) {
        String[] words = fullName.split(" ");
        return Arrays.stream(words, 0, words.length - 1)
                .map(word -> word.charAt(0) + "*".repeat(word.length() - 1))
                .collect(Collectors.joining(" ", "", words.length > 1 ? " " : "")) + words[words.length - 1];
    }
}
