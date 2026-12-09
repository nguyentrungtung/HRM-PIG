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
  system: {
    status: {
      ok: 'Hệ thống đang hoạt động',
      error: 'Không kết nối được máy chủ',
      retry: 'Thử lại',
    },
  },
};

export type Messages = typeof vi;
