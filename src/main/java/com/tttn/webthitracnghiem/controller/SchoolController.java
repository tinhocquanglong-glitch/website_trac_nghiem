package com.tttn.webthitracnghiem.controller;

import com.tttn.webthitracnghiem.model.Province;
import com.tttn.webthitracnghiem.model.School;
import com.tttn.webthitracnghiem.model.User;
import com.tttn.webthitracnghiem.repository.StudentTrackingClassRepository;
import com.tttn.webthitracnghiem.service.ILocationService;
import com.tttn.webthitracnghiem.service.IUserService;
import com.tttn.webthitracnghiem.service.SchoolManagementService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/school")
public class SchoolController {

    @Autowired
    private ILocationService locationService;

    @Autowired
    private IUserService userService;

    @Autowired
    private SchoolManagementService schoolManagementService;

    @Autowired
    private StudentTrackingClassRepository classRepository;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @ModelAttribute("admin")
    public User currentAdmin() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userService.findById(username);
    }

    @ModelAttribute("provinces")
    public List<Province> provinces() {
        return locationService.getAllProvinces();
    }

    @GetMapping("/list")
    public String listSchools(
            @RequestParam("keyword") Optional<String> keyword,
            @RequestParam("provinceCode") Optional<Integer> provinceCode,
            Model model,
            @PageableDefault(size = 10) Pageable pageable) {

        String kw = keyword.orElse(null);
        Integer provCode = provinceCode.orElse(null);

        Page<School> schools = locationService.searchSchools(kw, provCode, pageable);
        model.addAttribute("schools", schools);
        model.addAttribute("keyword", kw);
        model.addAttribute("selectedProvinceCode", provCode);

        return "school/list";
    }

    @GetMapping("/add")
    public String showAddForm(Model model) {
        model.addAttribute("school", new School());
        return "school/add";
    }

    @PostMapping("/add")
    public String addSchool(@Valid @ModelAttribute("school") School school,
                            BindingResult bindingResult,
                            RedirectAttributes redirectAttributes,
                            Model model) {
        if (bindingResult.hasErrors()) {
            return "school/add";
        }
        locationService.saveSchool(school);
        redirectAttributes.addFlashAttribute("message", "Thêm trường học thành công!");
        return "redirect:/school/list";
    }

    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable("id") Integer id, Model model) {
        School school = locationService.findSchoolById(id);
        if (school == null) {
            return "redirect:/school/list";
        }
        model.addAttribute("school", school);
        if (school.getProvinceCode() != null) {
            model.addAttribute("districts", locationService.getDistrictsByProvince(school.getProvinceCode()));
        }
        if (school.getDistrictCode() != null) {
            model.addAttribute("wards", locationService.getWardsByDistrict(school.getDistrictCode()));
        }
        return "school/edit";
    }

    @PostMapping("/update")
    public String updateSchool(@Valid @ModelAttribute("school") School school,
                               BindingResult bindingResult,
                               RedirectAttributes redirectAttributes,
                               Model model) {
        if (school.getId() != null) {
            School existingSchool = locationService.findSchoolById(school.getId());
            if (existingSchool != null) {
                Integer oldLevel = existingSchool.getSchoolLevel();
                Integer newLevel = school.getSchoolLevel();

                // Quy tắc: Không chuyển đổi ngang hàng giữa các cấp học (ví dụ Cấp 2 -> Cấp 1, Cấp 1 -> Cấp 3,...)
                if (oldLevel != null && newLevel != null && !oldLevel.equals(newLevel)) {
                    bindingResult.rejectValue("schoolLevel", "error.school",
                            "Không thể chuyển đổi ngang hàng giữa các cấp học (" + existingSchool.getSchoolLevelName() + " sang " + school.getSchoolLevelName() + "). Trường học chỉ có thể giữ nguyên cấp học hoặc nâng lên mô hình Liên cấp!");
                } else if (oldLevel == null && newLevel != null) {
                    // Nếu đang là Liên cấp: nếu đã có lớp học thì không thể hạ về đơn cấp
                    long classCount = classRepository != null ? classRepository.countBySchoolId(school.getId()) : 0L;
                    if (classCount > 0) {
                        bindingResult.rejectValue("schoolLevel", "error.school",
                                "Trường học đang hoạt động theo mô hình Liên cấp (đã có dữ liệu lớp học), không thể hạ về đơn cấp!");
                    }
                }
            }
        }

        if (bindingResult.hasErrors()) {
            if (school.getProvinceCode() != null) {
                model.addAttribute("districts", locationService.getDistrictsByProvince(school.getProvinceCode()));
            }
            if (school.getDistrictCode() != null) {
                model.addAttribute("wards", locationService.getWardsByDistrict(school.getDistrictCode()));
            }
            return "school/edit";
        }
        locationService.saveSchool(school);
        redirectAttributes.addFlashAttribute("message", "Cập nhật thông tin trường học thành công!");
        return "redirect:/school/list";
    }

    @GetMapping("/toggle/{id}")
    public String toggleStatus(@PathVariable("id") Integer id,
                               @RequestParam(value = "returnTo", required = false) String returnTo,
                               RedirectAttributes redirectAttributes) {
        if (id != null && id == 1) {
            redirectAttributes.addFlashAttribute("error", "Không thể khóa trường Thí sinh tự do mặc định của hệ thống!");
            return "redirect:" + safeReturnUrl(returnTo);
        }
        School school = locationService.findSchoolById(id);
        if (school != null) {
            school.setActive(!school.isActive());
            locationService.saveSchool(school);
            redirectAttributes.addFlashAttribute("message", school.isActive()
                    ? "Đã mở khóa trường " + school.getName() + "."
                    : "Đã khóa trường " + school.getName() + ". Tài khoản của trường không thể đăng nhập cho đến khi mở khóa.");
        }
        return "redirect:" + safeReturnUrl(returnTo);
    }

    @PostMapping("/delete/{id}")
    public String deleteSchool(@PathVariable("id") Integer id,
                               @RequestParam(value = "adminPassword", required = false) String adminPassword,
                               @RequestParam(value = "returnTo", required = false) String returnTo,
                               RedirectAttributes redirectAttributes) {
        if (id != null && id == 1) {
            redirectAttributes.addFlashAttribute("error", "Không thể xóa trường Thí sinh tự do mặc định của hệ thống!");
            return "redirect:" + safeReturnUrl(returnTo);
        }
        User admin = userService.findById(SecurityContextHolder.getContext().getAuthentication().getName());
        if (adminPassword == null || adminPassword.isEmpty() || admin == null
                || !passwordEncoder.matches(adminPassword, admin.getPassWord())) {
            redirectAttributes.addFlashAttribute("error", "Mật khẩu admin không đúng. Trường chưa bị xóa.");
            return "redirect:" + safeReturnUrl(returnTo);
        }
        try {
            School deleted = schoolManagementService.deleteSchool(id);
            redirectAttributes.addFlashAttribute("message", "Đã xóa trường " + deleted.getName() + ".");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:" + safeReturnUrl(returnTo);
    }

    /** Only returns to the two admin pages that list schools, never to an arbitrary URL. */
    private static String safeReturnUrl(String returnTo) {
        if (returnTo != null && (returnTo.startsWith("/user/list") || returnTo.startsWith("/school/list"))
                && !returnTo.contains("//") && !returnTo.contains("\\")) {
            return returnTo;
        }
        return "/school/list";
    }
}
