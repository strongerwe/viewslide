package io.github.strongerwe.viewslide.api;

import static io.github.strongerwe.viewslide.api.ErrorCode.*;

import io.github.strongerwe.viewslide.spi.*;
import java.util.*;

/**
 * 在一次受保护的会话操作内协商渲染路径、校验并发布结果。
 *
 * <p>类型：class；源文件：RenderBridge.java</p>
 * <p>创建时间：2026/12/28 15:19</p>
 *
 * @author stronger
 * @version 0.0.1
 * @since 2026/12/28
 */
public final class RenderBridge {
  private RenderBridge() {}

  /**
   * 绑定完整数据身份、版本、几何、请求值和执行顺序。
   *
   * <p>类型：record；源文件：RenderBridge.java</p>
   * <p>创建时间：2026/12/28 15:19</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  private record Key(
      Object identity, OpenOptions open, RenderRequest request, RenderSummary plan, Route route) {}

  /**
   * 将厂商负责的参数与留给几何采样后的公共处理分离。
   *
   * <p>类型：record；源文件：RenderBridge.java</p>
   * <p>创建时间：2026/12/28 15:19</p>
   *
   * @author stronger
   * @version 0.0.1
   * @since 2026/12/28
   */
  private record Route(
      RenderRule rule, RenderOptions nativeOptions, boolean software, Operation nativeOperation) {
    List<RenderStep> steps() {
      var steps = new ArrayList<RenderStep>();
      if (rule != null) {
        steps.add(rule.step());
      }
      if (software) {
        steps.add(RenderStep.JAVA_PIXEL);
      }
      return List.copyOf(steps);
    }
  }

  public static RenderResult render(SlideSession session, RenderRequest request, ImageCodec codec) {
    return session.read(() -> execute(session, request, codec));
  }

  private static RenderResult execute(SlideSession s, RenderRequest request, ImageCodec codec) {
    var plan = RegionPlan.create(s.metadata, request.region(), s.decoder);
    var route = negotiate(s, request, plan);
    var provider = s.provider.descriptor();
    var summary =
        new RenderSummary(
            request.operation(),
            request.options(),
            route.steps(),
            provider.providerId(),
            provider.version(),
            s.provider.libraryVersion(),
            codec.version() + "/area-1",
            s.metadata.colorSpace(),
            false);
    var key = new Key(s.cacheIdentity, s.options, request, summary, route);
    synchronized (s.engine) {
      s.checkVersion();
      s.scope.check();
      var cached = s.engine.cache.get(key);
      if (cached != null) {
        return cached.hit();
      }
    }
    s.engine.reserve(plan.bytes());
    try {
      PixelBuffer input = null;
      byte[] bytes = null;
      if (route.rule == null) {
        input = plan.decode(s.decoder);
      } else {
        var target =
            new RenderRequest(
                request.region(),
                route.nativeOperation == Operation.REGION ? null : request.tile(),
                route.nativeOptions);
        var raw = route.rule.step() == RenderStep.NATIVE_PIXEL ? plan.decode(s.decoder) : null;
        var call = new NativeRenderRequest(target, route.rule, plan.window(), raw);
        var result = invoke(s, call);
        if (result == null
            || !call.equals(result.performed())
            || !summary.colorSpace().equals(result.colorSpace())) {
          throw new SlideException(DECODE_FAILED, "native-result");
        }
        bytes = result.encoded();
        if (route.rule.encoded()) {
          if (bytes == null || result.pixels() != null) {
            throw new SlideException(DECODE_FAILED, "encoded");
          }
          var grid = request.region().grid();
          codec.verify(bytes, request.tile(), grid.width(), grid.height());
        } else {
          if (bytes != null) {
            throw new SlideException(DECODE_FAILED, "native-pixels");
          }
          input = plan.checked(result.pixels());
        }
      }
      PixelBuffer pixels = null;
      if (bytes == null) {
        pixels = plan.sample(input, route.software ? request.options() : RenderOptions.auto());
        if (request.tile() != null) {
          bytes = codec.encode(pixels, request.tile());
          pixels = null;
        }
      }
      var value = new RenderResult(pixels, bytes, summary);
      s.stage(key, value);
      return value;
    } finally {
      s.engine.release(plan.bytes());
    }
  }

  private static Route negotiate(SlideSession session, RenderRequest request, RegionPlan plan) {
    var o = request.options();
    var caps = session.capabilities.render();
    boolean style = !o.style().isEmpty();
    boolean softwareAllowed = o.mode() != RenderMode.NATIVE && plan.colorSpace().equals("sRGB");
    Route partial = null;
    if (o.mode() != RenderMode.SOFTWARE
        && (style || o.adjusted())
        && session.decoder instanceof NativeRenderAccess access) {
      var operations =
          request.tile() == null
              ? List.of(Operation.REGION)
              : List.of(Operation.TILE, Operation.REGION);
      for (var operation : operations) {
        var target =
            operation == Operation.TILE ? request : new RenderRequest(request.region(), null, o);
        for (var rule : caps.rules().getOrDefault(operation, List.of())) {
          if (!rule.styles().contains(o.style()) || !rule.colorSpace().equals(plan.colorSpace())) {
            continue;
          }
          if (rule.step() == RenderStep.NATIVE_STATE && !(access instanceof StatefulRenderAccess)) {
            continue;
          }
          if (rule.step() == RenderStep.NATIVE_PIXEL && !caps.rawAvailable()) {
            continue;
          }
          if (plan.window().width() == 0 || plan.window().height() == 0) {
            continue;
          }
          if (rule.encoded() && (target.tile() == null || rule.step() == RenderStep.NATIVE_PIXEL)) {
            continue;
          }
          boolean adjustments =
              o.contrast() == 1
                  && o.brightness() == 0
                  && o.gamma() >= rule.minGamma()
                  && o.gamma() <= rule.maxGamma()
                  && (o.gamma() == 1 || plan.exact());
          if (adjustments && access.matches(target, rule)) {
            return new Route(rule, o, false, operation);
          }
          if (style
              && softwareAllowed
              && rule.softwareAfter()
              && !rule.encoded()
              && rule.minGamma() <= 1
              && rule.maxGamma() >= 1) {
            var nativeOptions = new RenderOptions(o.mode(), o.style(), 1, 0, 1);
            if (partial == null
                && access.matches(
                    new RenderRequest(target.region(), target.tile(), nativeOptions), rule)) {
              partial = new Route(rule, nativeOptions, true, operation);
            }
          }
        }
      }
    }
    if (partial != null) {
      return partial;
    }
    if (!caps.rawAvailable() || style || o.adjusted() && !softwareAllowed) {
      throw new SlideException(UNSUPPORTED_FEATURE, "negotiate");
    }
    return new Route(null, null, o.adjusted(), null);
  }

  private static NativeResult invoke(SlideSession s, NativeRenderRequest call) {
    var access = (NativeRenderAccess) s.decoder;
    var state =
        call.rule().step() == RenderStep.NATIVE_STATE ? (StatefulRenderAccess) access : null;
    SlideException failure = null;
    try {
      if (state != null) {
        if (!state.baseline()) {
          s.poison();
          throw new SlideException(STATE_RESTORE_FAILED, "baseline");
        }
        state.apply(call.target().options());
      }
      return access.render(call);
    } catch (RuntimeException | LinkageError ex) {
      failure = SlideException.wrap(ex, DECODE_FAILED, "native-render", s.metadata.providerId());
      throw failure;
    } finally {
      if (state != null) {
        try {
          state.restore();
          if (!state.baseline()) {
            throw new IllegalStateException();
          }
        } catch (RuntimeException | LinkageError ex) {
          s.poison();
          var error = new SlideException(STATE_RESTORE_FAILED, "restore", s.metadata.providerId());
          if (failure == null) {
            throw error;
          } else {
            failure.addSuppressed(error);
          }
        }
      }
    }
  }
}
