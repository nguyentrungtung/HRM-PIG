/** Vietnamese texts (default language). Keys: feature.screen.item (frontend.md §5). */
export const vi = {
  app: { name: 'HRM-PIG' },
  common: {
    notFound: {
      title: 'Không tìm thấy trang',
      description: 'Đường dẫn không tồn tại hoặc đã bị thay đổi.',
      backHome: 'Về trang chủ',
    },
    error: {
      title: 'Đã có lỗi xảy ra',
      description: 'Vui lòng tải lại trang hoặc thử lại sau.',
    },
  },
  home: { title: 'Trang chủ' },
  identity: {
    login: {
      title: 'Đăng nhập',
      email: 'Email',
      password: 'Mật khẩu',
      submit: 'Đăng nhập',
      forgot: 'Quên mật khẩu?',
      emailRequired: 'Vui lòng nhập email',
      emailInvalid: 'Email không hợp lệ',
      passwordRequired: 'Vui lòng nhập mật khẩu',
      badCredentials: 'Email hoặc mật khẩu không đúng',
      locked: 'Tài khoản tạm khoá 15 phút do nhập sai nhiều lần. Vui lòng thử lại sau.',
      failed: 'Không đăng nhập được. Vui lòng thử lại sau.',
    },
    logout: 'Đăng xuất',
  },
  system: {
    status: {
      ok: 'Hệ thống đang hoạt động',
      error: 'Không kết nối được máy chủ',
      retry: 'Thử lại',
    },
  },
};

export type Messages = typeof vi;
