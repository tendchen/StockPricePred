if (config.devServer) {
    config.devServer.proxy = [
        {
            context: ['/api/yahoo'],
            target: 'https://query2.finance.yahoo.com',
            changeOrigin: true,
            pathRewrite: { '^/api/yahoo': '' },
            secure: false
        },
        {
            context: ['/api/twse'],
            target: 'https://mis.twse.com.tw',
            changeOrigin: true,
            pathRewrite: { '^/api/twse': '' },
            secure: false
        }
    ];
}
