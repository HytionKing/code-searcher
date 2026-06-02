package com.codesearcher.util;

import com.codesearcher.config.AppProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PortPool {

    private final AppProperties props;
    private final ConcurrentHashMap<Integer, Boolean> reserved = new ConcurrentHashMap<>();

    public PortPool(AppProperties props) {
        this.props = props;
    }

    /** 分配一个空闲端口。返回 -1 表示无可用端口。 */
    public synchronized int acquire() {
        int start = props.getPortPool().getStart();
        int end = props.getPortPool().getEnd();
        for (int p = start; p <= end; p++) {
            if (reserved.containsKey(p)) continue;
            if (isFree(p)) {
                reserved.put(p, true);
                return p;
            }
        }
        return -1;
    }

    public void release(int port) {
        reserved.remove(port);
    }

    private boolean isFree(int port) {
        try (ServerSocket s = new ServerSocket(port)) {
            s.setReuseAddress(true);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
