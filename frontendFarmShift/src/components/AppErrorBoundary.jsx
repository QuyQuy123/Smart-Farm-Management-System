import React from 'react';

export class AppErrorBoundary extends React.Component {
  state = { failed: false };

  static getDerivedStateFromError() { return { failed: true }; }

  render() {
    if (this.state.failed) return (
      <main className="farmshift-card" role="alert">
        <h1>Không thể hiển thị trang</h1>
        <p>Đã xảy ra lỗi hệ thống. Vui lòng tải lại trang để tiếp tục.</p>
        <button type="button" className="farmshift-btn farmshift-btn-mint" onClick={() => window.location.reload()}>Tải lại trang</button>
      </main>
    );
    return this.props.children;
  }
}
