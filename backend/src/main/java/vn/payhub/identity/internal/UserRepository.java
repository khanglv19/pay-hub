package vn.payhub.identity.internal;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Các thao tác đổi trạng thái tài khoản đều khóa dòng user trước để không chạy chồng nhau. */
interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByPhone(String phone);

    Optional<User> findByEmail(String email);

    @Query("select u from User u where u.phone like :pattern escape '!' or upper(u.fullName) like :pattern escape '!' order by u.id desc")
    List<User> search(String pattern, Limit limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.phone = :phone")
    Optional<User> lockByPhone(String phone);
}
