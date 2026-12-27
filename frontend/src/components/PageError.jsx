import { Component } from 'react'

// 화면 파일을 내려받지 못했을 때(인터넷 끊김 등) 빈 화면 대신 안내를 보여 준다. 다른 주소(path)로 옮기면 안내를 걷는다
export default class PageError extends Component {
  state = { failed: false }

  static getDerivedStateFromError() {
    return { failed: true }
  }

  componentDidUpdate(prev) {
    if (this.state.failed && prev.path !== this.props.path) this.setState({ failed: false })
  }

  render() {
    if (!this.state.failed) return this.props.children
    return (
      <section className="section">
        <div className="container">
          <p className="empty">화면을 불러오지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요.</p>
          <button className="btn btn-primary" type="button" onClick={() => window.location.reload()}>새로고침</button>
        </div>
      </section>
    )
  }
}
