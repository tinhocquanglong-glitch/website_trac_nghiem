package com.tttn.webthitracnghiem.config;

import com.tttn.webthitracnghiem.service.impl.MyUserDetailServiceImpl;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfigurerAdapter;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import com.tttn.webthitracnghiem.repository.UserRepository;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.model.School;
import org.springframework.security.web.context.SecurityContextPersistenceFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.authentication.rememberme.InMemoryTokenRepositoryImpl;
import org.springframework.security.web.authentication.rememberme.PersistentTokenRepository;


@Configuration
@EnableWebSecurity
public class WebSecurityConfig extends WebSecurityConfigurerAdapter {
    @Autowired
    private MyUserDetailServiceImpl myUserDetailService;

    @Autowired
    private UserRepository userRepository;

    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Override
    protected void configure(AuthenticationManagerBuilder auth) throws Exception {
        auth.userDetailsService(myUserDetailService).passwordEncoder(passwordEncoder());
    }

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http.headers().frameOptions().sameOrigin();
        http.csrf().requireCsrfProtectionMatcher(new AndRequestMatcher(CsrfFilter.DEFAULT_CSRF_MATCHER,
                        new OrRequestMatcher(new AntPathRequestMatcher("/tai-lieu/chia-se/**"),
                                new AntPathRequestMatcher("/classroom-quiz/**"),
                                new AntPathRequestMatcher("/question/ai-generate-from-file/preview"),
                                new AntPathRequestMatcher("/question/ai-generate-from-file/save"),
                                new AntPathRequestMatcher("/question/ai-generate-from-file/figure"))))
                .and()
                .formLogin().loginPage("/login")
                .failureHandler((request, response, exception) -> {
                    if (exception instanceof DisabledException) {
                        response.sendRedirect(request.getContextPath() + "/login?userDeleted=true");
                    } else if (exception instanceof LockedException) {
                        response.sendRedirect(request.getContextPath() + "/login?locked=true");
                    } else {
                        response.sendRedirect(request.getContextPath() + "/login?error=true");
                    }
                })
                .defaultSuccessUrl("/role", true)
                .and()
                .logout().logoutRequestMatcher(new AntPathRequestMatcher("/logout"))
                .and()
                .addFilterAfter(new OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
                            throws ServletException, IOException {
                        org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
                        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                            boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
                            if (!isAdmin) {
                                User u = userRepository.findById(auth.getName()).orElse(null);
                                if (u != null) {
                                    if (!u.isActive()) {
                                        org.springframework.security.core.context.SecurityContextHolder.clearContext();
                                        HttpSession session = request.getSession(false);
                                        if (session != null) session.invalidate();
                                        response.sendRedirect(request.getContextPath() + "/login?userDeleted=true");
                                        return;
                                    }
                                    School s = u.getTrackingClass() != null && u.getTrackingClass().getSchool() != null
                                            ? u.getTrackingClass().getSchool()
                                            : u.getSchool();
                                    if (s != null) {
                                        if (s.isDeleted()) {
                                            org.springframework.security.core.context.SecurityContextHolder.clearContext();
                                            HttpSession session = request.getSession(false);
                                            if (session != null) session.invalidate();
                                            response.sendRedirect(request.getContextPath() + "/login?deleted=true");
                                            return;
                                        } else if (!s.isActive()) {
                                            org.springframework.security.core.context.SecurityContextHolder.clearContext();
                                            HttpSession session = request.getSession(false);
                                            if (session != null) session.invalidate();
                                            response.sendRedirect(request.getContextPath() + "/login?locked=true");
                                            return;
                                        }
                                    }
                                }
                            }
                        }
                        filterChain.doFilter(request, response);
                    }
                }, SecurityContextPersistenceFilter.class)
                .authorizeRequests()
                .antMatchers("/role", "/api/location/**", "/uploads/**", "/api/rank/**", "/scoreboard").permitAll()
                .antMatchers("/classroom-quiz/manage", "/classroom-quiz/manage/**").hasRole("TEACHER")
                .antMatchers("/classroom-quiz", "/classroom-quiz/**").permitAll()
                .antMatchers(HttpMethod.POST, "/tai-lieu/chia-se/**").hasRole("TEACHER")
                .antMatchers("/tai-lieu/chia-se/dang", "/tai-lieu/chia-se/cua-toi").hasRole("TEACHER")
                .antMatchers("/tai-lieu/chia-se/thong-bao").hasRole("USER")
                .antMatchers("/tai-lieu/chia-se", "/tai-lieu/chia-se/**").hasAnyRole("USER", "TEACHER")
                .antMatchers("/chat/**", "/api/chat/**", "/ws", "/ws/**")
                    .hasAnyRole("ADMIN", "SCHOOL_ADMIN", "TEACHER")
                .antMatchers("/school-admin/**").hasAnyRole("ADMIN", "SCHOOL_ADMIN")
                .antMatchers("/user/create-teacher").hasAnyRole("ADMIN", "SCHOOL_ADMIN")
                .antMatchers("/user/delete/**").hasAnyRole("ADMIN", "SCHOOL_ADMIN")
                .antMatchers("/user/editMember/**", "/user/update")
                    .hasAnyRole("ADMIN", "SCHOOL_ADMIN", "TEACHER")
                .antMatchers("/user/reset-password", "/user/editPass/**", "/user/updatePass")
                    .hasAnyRole("ADMIN", "SCHOOL_ADMIN", "TEACHER")
                .antMatchers("/user/update-role").hasRole("ADMIN")
                .antMatchers("/user/**", "/school/**").hasRole("ADMIN")
                .antMatchers("/subject/create", "/subject/edit/**", "/subject/delete/**")
                    .hasAnyRole("ADMIN", "SCHOOL_ADMIN")
                .antMatchers("/api/subject/**").hasAnyRole("ADMIN", "SCHOOL_ADMIN")
                .antMatchers("/api/subjectClasses/**", "/api/chapter/**", "/api/lesson/**", "/api/document/**")
                    .hasAnyRole("ADMIN", "SCHOOL_ADMIN", "TEACHER")
                .antMatchers("/lesson-plans/**", "/curriculum", "/curriculum/**", "/api/curriculum", "/api/curriculum/**")
                    .hasAnyRole("ADMIN", "SCHOOL_ADMIN", "TEACHER")
                // Cho phép học sinh và giáo viên tải ảnh bài làm tự luận
                .antMatchers("/api/exam/upload-essay-image").hasAnyRole("USER", "TEACHER", "SCHOOL_ADMIN", "ADMIN")
                // Question and exam APIs expose answers; only staff pages call them.
                .antMatchers("/api/question", "/api/question/**", "/api/exam", "/api/exam/**", "/api/student-tracking/**")
                    .hasAnyRole("ADMIN", "SCHOOL_ADMIN", "TEACHER")
                .antMatchers("/exam/**", "/question/**", "/news/**", "/document/**", "/class/**",
                        "/lesson/**", "/chapter/**", "/student-tracking/**", "/teacher/**").hasAnyRole("ADMIN", "SCHOOL_ADMIN", "TEACHER")
                .antMatchers("/practice/**").hasAnyRole("USER", "TEACHER", "SCHOOL_ADMIN", "ADMIN")
                .antMatchers("/student/exams", "/student/statistics", "/student/results/**").hasAnyRole("USER", "TEACHER", "SCHOOL_ADMIN", "ADMIN")
                .antMatchers("/quiz1/**", "/subject/**", "/score/**", "/history/**",
                        "/submit1/**", "/view", "/editMember", "/editPass", "/lesson-materials/**", "/api/lesson-materials/**").hasAnyRole("USER", "TEACHER", "SCHOOL_ADMIN", "ADMIN");
//                .anyRequest().authenticated();
        http.authorizeRequests().and().rememberMe().tokenRepository(this.persistentTokenRepository()).
                tokenValiditySeconds(60 * 60 * 24 * 30); // 30 ngày
    }

    @Bean
    public PersistentTokenRepository persistentTokenRepository() {
        InMemoryTokenRepositoryImpl inMemoryTokenRepository = new InMemoryTokenRepositoryImpl();
        return inMemoryTokenRepository;
    }

    @Bean
    public ModelMapper modelMapper() {
        return new ModelMapper();
    }

}
