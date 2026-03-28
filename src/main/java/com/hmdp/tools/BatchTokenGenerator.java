package com.hmdp.tools;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.RandomUtil;
import com.hmdp.HmDianPingApplication;
import com.hmdp.dto.UserDTO;
import com.hmdp.entity.User;
import com.hmdp.service.IUserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.hmdp.utils.RedisConstants.LOGIN_USER_KEY;
import static com.hmdp.utils.RedisConstants.LOGIN_USER_TTL;
import static com.hmdp.utils.SystemConstants.USER_NICK_NAME_PREFIX;

@Slf4j
@Component
@ConditionalOnProperty(name = "hmdp.tools.token-generator.enabled", havingValue = "true")
public class BatchTokenGenerator implements ApplicationRunner {

    @Resource
    private IUserService userService;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    public static void main(String[] args) {
        SpringApplication application = new SpringApplication(HmDianPingApplication.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        Map<String, Object> defaults = new HashMap<>();
        defaults.put("hmdp.seckill.consumer-enabled", "false");
        defaults.put("hmdp.tools.token-generator.enabled", "true");
        application.setDefaultProperties(defaults);
        ConfigurableApplicationContext context = application.run(args);
        int exitCode = SpringApplication.exit(context);
        System.exit(exitCode);
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        int count = getIntOption(args, "count", 200);
        long startPhone = getLongOption(args, "startPhone", 13900000000L);
        Path outputPath = Paths.get(getOption(args, "output", "benchmark/tokens.csv"));
        Path detailPath = Paths.get(getOption(args, "detailOutput", "benchmark/tokens-detail.csv"));

        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }
        if (detailPath.getParent() != null) {
            Files.createDirectories(detailPath.getParent());
        }

        try (BufferedWriter tokenWriter = Files.newBufferedWriter(outputPath, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
             BufferedWriter detailWriter = Files.newBufferedWriter(detailPath, StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            tokenWriter.write("token");
            tokenWriter.newLine();
            detailWriter.write("phone,token,userId");
            detailWriter.newLine();
            for (int i = 0; i < count; i++) {
                String phone = String.valueOf(startPhone + i);
                User user = getOrCreateUser(phone);
                String token = createToken(user);
                tokenWriter.write(token);
                tokenWriter.newLine();
                detailWriter.write(phone + "," + token + "," + user.getId());
                detailWriter.newLine();
            }
        }

        log.info("批量生成token完成，count={}, output={}, detailOutput={}",
                count, outputPath.toAbsolutePath(), detailPath.toAbsolutePath());
    }

    private User getOrCreateUser(String phone) {
        User user = userService.lambdaQuery().eq(User::getPhone, phone).one();
        if (user != null) {
            return user;
        }
        user = new User();
        user.setPhone(phone);
        user.setNickName(USER_NICK_NAME_PREFIX + RandomUtil.randomString(10));
        userService.save(user);
        return user;
    }

    private String createToken(User user) {
        String token = UUID.randomUUID().toString(true);
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        Map<String, Object> userMap = BeanUtil.beanToMap(userDTO, new HashMap<>(),
                CopyOptions.create()
                        .setIgnoreNullValue(true)
                        .setFieldValueEditor((fieldName, fieldValue) -> fieldValue == null ? null : fieldValue.toString()));
        String tokenKey = LOGIN_USER_KEY + token;
        stringRedisTemplate.opsForHash().putAll(tokenKey, userMap);
        stringRedisTemplate.expire(tokenKey, LOGIN_USER_TTL, TimeUnit.MINUTES);
        return token;
    }

    private String getOption(ApplicationArguments args, String name, String defaultValue) {
        if (!args.containsOption(name)) {
            return defaultValue;
        }
        return args.getOptionValues(name).get(0);
    }

    private int getIntOption(ApplicationArguments args, String name, int defaultValue) {
        return Integer.parseInt(getOption(args, name, String.valueOf(defaultValue)));
    }

    private long getLongOption(ApplicationArguments args, String name, long defaultValue) {
        return Long.parseLong(getOption(args, name, String.valueOf(defaultValue)));
    }
}
